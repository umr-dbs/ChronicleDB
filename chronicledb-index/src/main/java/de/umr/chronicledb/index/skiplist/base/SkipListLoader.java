package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.pages.PageEntry;
import de.umr.chronicledb.index.skiplist.pages.SkipListPage;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import lombok.Getter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

/**
 * This class is responsible for loading a {@link AbstractFrugalSkipList}. This may
 * either be a regular load or a recovery after a system crash.
 */
final class SkipListLoader<Key extends Comparable<Key>, Value> implements Closeable {

    /**
     * The logger
     */
    private static final Logger log = LogManager.getLogger();

    /**
     * The index configuration
     */
    private final SkipListConfig<Key, Value> config;

    /**
     * The index' container
     */
    private final Container container;

    /**
     * The head index file
     */
    private final RawBlockIO headIndexFile;

//    private final IDPredictor<Key, Value> idPredictor;

    /**
     * Creates a new SkipListLoader instance
     *
     * @param config    The index configuration.
     * @param container The index' container.
     * @throws IOException On any I/O error during creation.
     */
    SkipListLoader(SkipListConfig<Key, Value> config, Container container) throws IOException {
        this.config = config;
        this.container = container;
        final Path headIndexFilePath = config.getDirectory().resolve(config.getName() + ".flk");
        this.headIndexFile = new FileChannelBlockIO(headIndexFilePath, config.getBlockSize(), false);
//        this.idPredictor = new IDPredictor<>(config);
    }

    /**
     * Marks the head-index layout. A file whose first int is not this was written by an older
     * build (which stored a different set of fields) and cannot be read back safely, so it is
     * treated as empty rather than misparsed. Bump this whenever the layout changes.
     */
    private static final int HEAD_INDEX_MAGIC = 0x534B4C32; // "SKL2"

    /**
     * Writes out the current state of the head index.
     *
     * @param headIndex       The headIndex to write.
     * @param nextPredictedId The id the next page would have been given. Restoring it keeps the
     *                        predicted ids of the reopened list clear of the block ids already
     *                        in the container; see {@link AbstractFrugalSkipList#restoreHeadIndex}.
     * @param minKey          The smallest key in the list, or {@code null} if it is empty.
     * @param maxKey          The largest key in the list, or {@code null} if it is empty.
     * @throws IOException On any I/O error.
     */
    public synchronized void writeHeadIndex(HashMap<String, HeadIndexEntry<Value>> headIndex,
                                            long nextPredictedId,
                                            Key minKey, Key maxKey) throws IOException {
        // TODO preliminary: a single block holds the whole head index, which is enough for a
        // handful of member streams but will overflow with many. Make it a length-prefixed
        // sequence across blocks before relying on this.
        // TODO preliminary: no checksum and no atomic replace - a crash between truncate and
        // writeBlock leaves an empty head index, i.e. an index that reads as empty.
        // Called only from AbstractFrugalSkipList.close(), so the cost is paid once per list.
        ByteBuffer buffer = ByteBuffer.allocate(config.getBlockSize());
        buffer.putInt(HEAD_INDEX_MAGIC);
        buffer.putLong(nextPredictedId);

        // Without the key range, getKeyRange() stays empty on reopen and every range-less scan
        // returns an empty cursor however intact the pages are. minKey and maxKey are set and
        // cleared together, so one flag covers both.
        buffer.put((byte) (maxKey != null ? 1 : 0));
        if (maxKey != null) {
            FixedSizeSerializer<Key> keys = config.getValueDescription().getKeySerializer();
            keys.serialize(minKey, buffer);
            keys.serialize(maxKey, buffer);
        }

        buffer.putInt(headIndex.size());
        for (Map.Entry<String, HeadIndexEntry<Value>> entry : headIndex.entrySet()) {
            byte[] name = entry.getKey().getBytes(StandardCharsets.UTF_8);
            buffer.putInt(name.length);
            buffer.put(name);
            buffer.putLong(entry.getValue().getTid().getBlockId());
            buffer.putInt(entry.getValue().getTid().getIndex());
            buffer.putShort(entry.getValue().getLevel());
        }
        buffer.rewind();
        headIndexFile.truncate(0);
        headIndexFile.writeBlock(0, buffer);
        log.debug("Wrote head index with {} member stream(s), next predicted id {}, key range [{}, {}].",
                headIndex.size(), nextPredictedId, minKey, maxKey);
    }

    /**
     * Reads back what {@link #writeHeadIndex} stored.
     *
     * The cached page entry is not stored - only the TID and the level. The list resolves the
     * entry itself, because it owns the buffer the page has to be read through.
     *
     * TODO preliminary: returns an empty state for an index that was never closed cleanly. There
     * is no recovery by scanning the container, so an unclean shutdown still loses the heads.
     */
    public synchronized StoredState<Key> readHeadIndex() throws IOException {
        Map<String, StoredHead> heads = new LinkedHashMap<>();
        if (headIndexFile.getNumberOfBlocks() == 0)
            return new StoredState<>(heads, 0L, null, null);

        ByteBuffer buffer = ByteBuffer.allocate(config.getBlockSize());
        headIndexFile.readBlock(0, buffer);
        buffer.rewind();
        int magic = buffer.getInt();
        if (magic != HEAD_INDEX_MAGIC) {
            log.warn("Head index of '{}' has no recognised header (0x{}); treating it as empty.",
                    config.getName(), Integer.toHexString(magic));
            return new StoredState<>(heads, 0L, null, null);
        }
        long nextPredictedId = buffer.getLong();

        Key minKey = null;
        Key maxKey = null;
        if (buffer.get() == 1) {
            FixedSizeSerializer<Key> keys = config.getValueDescription().getKeySerializer();
            minKey = keys.deserialize(buffer);
            maxKey = keys.deserialize(buffer);
        }

        int count = buffer.getInt();
        if (count < 0 || count > buffer.capacity() || nextPredictedId < 0) {
            log.warn("Head index of '{}' looks corrupt (count={}, nextPredictedId={});"
                    + " treating it as empty.", config.getName(), count, nextPredictedId);
            return new StoredState<>(heads, 0L, null, null);
        }
        for (int i = 0; i < count; i++) {
            byte[] name = new byte[buffer.getInt()];
            buffer.get(name);
            TID tid = new TID(buffer.getLong(), buffer.getInt());
            heads.put(new String(name, StandardCharsets.UTF_8), new StoredHead(tid, buffer.getShort()));
        }
        log.debug("Read head index with {} member stream(s), next predicted id {}, key range [{}, {}].",
                heads.size(), nextPredictedId, minKey, maxKey);
        return new StoredState<>(heads, nextPredictedId, minKey, maxKey);
    }

    /**
     * Everything the last clean close left behind: where the heads are, where ids continue, and
     * the key range the reopened list reports through {@code getKeyRange()}.
     */
    static final class StoredState<K> {
        final Map<String, StoredHead> heads;
        final long nextPredictedId;
        final K minKey;
        final K maxKey;

        StoredState(Map<String, StoredHead> heads, long nextPredictedId, K minKey, K maxKey) {
            this.heads = heads;
            this.nextPredictedId = nextPredictedId;
            this.minKey = minKey;
            this.maxKey = maxKey;
        }
    }

    /** What survives on disk for one member stream: where its head is, and at which level. */
    static final class StoredHead {
        final TID tid;
        final short level;

        StoredHead(TID tid, short level) {
            this.tid = tid;
            this.level = level;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void close() throws IOException {
        this.headIndexFile.close();
    }

//    /**
//     * Shortcut for creating a page from a block. Pages loaded by this method
//     * will not contain any spare space.
//     *
//     * @param block The block to create the page for.
//     * @return The page represented by the given block.
//     */
//    private SkipListPage<Key, Value> loadPage(Block block) {
//        return SkipListPage.load(config, block, 0f);
//    }
//
//    @SuppressWarnings("unchecked")
//    private <T extends SkipListPage<Key, Value>> T reloadPageWithSpare(T page) {
//        return (T) SkipListPage.load(config, page.getBlock(), config.getSpare());
//    }
//
//    /**
//     * Shortcut for creating a new empty page. Pages created by this method will
//     * not provide any spare space.
//     *
//     * @param prev  The previous neighbor reference of the new page.
//     * @return A new empty page.
//     */
//    private SkipListPage<Key, Value> newPage(OptionalLong prev) {
//        SkipListPage<Key, Value> result = SkipListPage.create(config, 0f);
//        result.setPrev(prev);
//        return result;
//    }


    /**
     * Loads the index state. Executing recovery actions if required.
     *
     * @return The loaded/recovered transient index state.
     * @throws IOException
     *             On any error loading the state.
     */
    public synchronized SkipListLoadResult<Key, Value> load() throws IOException {

        SkipListLoadResult<Key, Value> result = new SkipListLoadResult<>();
//        result.headIndex.put(this.config.getName(), null);
//        System.out.println("Stream name stack : "+ config.getName());
//        result.frugalPointersComputed.put(this.config.getName(), new Stack<>());
        //todo recovery
        return result;
    }


    /**
     * The result of a {@link SkipListLoader#load()} operation
     *
     * @param <Key>   The index' key type.
     * @param <Value> The index' value type.
     */
    @Getter
    public static class SkipListLoadResult<Key extends Comparable<Key>, Value> {

        /**
         * The head index
         */
        private final HashMap<String, HeadIndexEntry<Value>> headIndex = new HashMap<>();

        private PageEntry<Key, Value> pageInBuffer;

        private final HashMap<String, Stack<Ridgy>> frugalPointersComputed = new HashMap<>();

        /**
         * The maximum key stored within the index
         */
        private Key maxKey = null;
        /**
         * The minimum key stored within the index
         */
        private Key minKey = null;

        private SkipListLoadResult() {
        }


        /**
         * @return The maximum key stored within the index.
         */
        public Optional<Key> getMaxKey() {
            return Optional.ofNullable(this.maxKey);
        }

        /**
         * @return The minimum key stored within the index.
         */
        public Optional<Key> getMinKey() {
            return Optional.ofNullable(this.minKey);
        }
    }

}
