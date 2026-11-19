package de.umr.chronicledb.index.skiplist.pages;

import de.umr.chronicledb.common.util.Constants;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.SkipListIndexValueDescription;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.Getter;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

public abstract class SkipListPage<Key extends Comparable<Key>, Value> {

    /**
     * Internal mapping for unset page reference
     */
    private static final long UNMAPPED_POINTER = Long.MIN_VALUE;

    /**
     * The byte position of the previous sibling reference
     */
    private static final int OFFSET_PREV = 0;

    /**
     * The byte position of the next sibling reference
     */
    private static final int OFFSET_NEXT = OFFSET_PREV + Long.BYTES;

    /**
     * The byte position of the entry count information
     */
    private static final int OFFSET_ENTRY_COUNT = OFFSET_NEXT + Long.BYTES;

    /**
     * The byte position of the first entry
     */
    static final int OFFSET_DATA_START = OFFSET_ENTRY_COUNT + Short.BYTES;

    /**
     * The byte position of the first entry
     */
    static final int OFFSET_DATA_NEXT_POS = 2 * Long.BYTES + 2 * Integer.BYTES;


    /**
     * The backing block instance
     */
    @Getter
    private final Block block;

    /**
     * A reference to the backing block's byte buffer
     */
    protected final ByteBuffer bytes;


    protected SkipListPage(Block block, ByteBuffer bytes) {
        this.block = block;
        this.bytes = bytes;
    }

    /**
     * Creates a new page. This is a {@link FrugalPage}
     *
     * @param <Key>   The key type.
     * @param <Value> The value type.
     * @param config  The index configuration.
     * @param spare   The spare space to use in [0,1).
     * @return A new page for the given level.
     */
    public static <Key extends Comparable<Key>, Value> SkipListPage<Key, Value> create(SkipListConfig<Key, Value> config,
                                                                                       float spare) {

        assert spare >= 0.0 && spare < 1.0f;
        Block block = config.getBlockFactory().create(config.getBlockSize());
        ByteBuffer bytes = block.getBytes();

        bytes.putLong(OFFSET_PREV, UNMAPPED_POINTER);
        bytes.putLong(OFFSET_NEXT, UNMAPPED_POINTER);
        bytes.putShort(OFFSET_ENTRY_COUNT, (short) 0);

        SkipListPage<Key, Value> result = new FrugalPage<>(config, block, bytes);

        final int targetLimit = result.bytes.capacity() - (int) (result.bytes.capacity() * spare);
        result.bytes.limit(targetLimit);
        return result;
    }


    /**
     * Loads a page from the given block. Not that when loading a page, there is
     * no spare space reserved.
     *
     * @param <Key>   The key type.
     * @param <Value> The value type.
     * @param config  The index configuration.
     * @param block   The block containing the page's bytes.
     * @return The loaded page.
     */
    public static <Key extends Comparable<Key>, Value> SkipListPage<Key, Value> load(SkipListConfig<Key, Value> config,
                                                                                     Block block) {
        return load(config, block, 0f);
    }

    /**
     * Loads a page from the given block. Not that when loading a page, there is
     * no spare space reserved.
     *
     * @param <Key>   The key type.
     * @param <Value> The value type.
     * @param config  The index configuration.
     * @param block   The block containing the page's bytes.
     * @param spare   The spare space to reserve in [0,1).
     * @return The loaded page.
     */
    public static <Key extends Comparable<Key>, Value> SkipListPage<Key, Value> load(SkipListConfig<Key, Value> config,
                                                                                     Block block, float spare) {
        assert block.getSize() == config.getBlockSize();
        ByteBuffer blockBytes = block.getBytes();
        assert blockBytes.remaining() == block.getSize();
        SkipListPage<Key, Value> result = new FrugalPage<>(config, block, blockBytes);

        final int targetLimit = result.bytes.capacity() - (int) (result.bytes.capacity() * spare);
        // Set spare
        result.bytes.limit(Math.max(targetLimit, result.getMinimumCapacity(config.getValueDescription())));
        return result;
    }

    /**
     * Makes the reserved spare space available for inserts. This method has no
     * effect, if there was no reserved spare space.
     */
    public final void discardSpare() {
        this.bytes.limit(this.bytes.capacity());
    }

    /**
     * @return The number of entries stored in this page.
     */
    public int getEntryCount() {
        return Short.toUnsignedInt(bytes.getShort(OFFSET_ENTRY_COUNT));
    }

    /**
     * Sets the number of entries stored in this page.
     *
     * @param value The number to set.
     */
    final void setEntryCount(int value) {
        assert value >= 0 && value < Constants.USHORT_MAX_VALUE;
        bytes.putShort(OFFSET_ENTRY_COUNT, (short) value);
    }

    /**
     * @return The reference to the previous sibling of this page.
     */
    public final OptionalLong getPrev() {
        long value = bytes.getLong(OFFSET_PREV);
        return value == UNMAPPED_POINTER ? OptionalLong.empty() : OptionalLong.of(value);
    }

    /**
     * Sets the reference to the previous sibling of this page.
     *
     * @param value The reference.
     */
    public final void setPrev(OptionalLong value) {
        bytes.putLong(OFFSET_PREV, value.orElse(UNMAPPED_POINTER));
    }

    /**
     * @return The reference to the next sibling of this page.
     */
    public final OptionalLong getNext() {
        long value = bytes.getLong(OFFSET_NEXT);
        return value == UNMAPPED_POINTER ? OptionalLong.empty() : OptionalLong.of(value);
    }

    /**
     * Sets the reference to the next sibling of this page.
     *
     * @param value The reference.
     */
    public final void setNext(OptionalLong value) {
        bytes.putLong(OFFSET_NEXT, value.orElse(UNMAPPED_POINTER));
    }

    /**
     * @return <code>true</code> if this page contains no entries,
     * <code>false</code> otherwise.
     */
    public final boolean isEmpty() {
        return getEntryCount() == 0;
    }

    /**
     * Creates a copy this this page.
     *
     * @param blockFactory The factory to allocate a backing block for the new page.
     * @return A new independent copy of this page.
     */
    public abstract SkipListPage<Key, Value> copy(BlockFactory blockFactory);


    /**
     * @param desc
     * @return The minimum required capacity to hold all current entries
     */
    protected abstract int getMinimumCapacity(SkipListIndexValueDescription<Key, Value> desc);

    /**
     * @param desc The index description.
     * @return The largest key of this page.
     */
    public abstract Optional<Key> getMaxKey(SkipListIndexValueDescription<Key, Value> desc);

    public abstract Optional<Map.Entry<Integer, CacheEntry<Value>>> append(Value value, IndexValueDescription<Key, Value> desc, TID previous, TID ridgy);

    public abstract void updateNextPointer(TID current, TID next);

    public abstract Optional<CacheEntry<Value>> getEntry(int i);

    public abstract Optional<Value> getEntryValue(int i);

    public abstract void updateEntry(int i, CacheEntry<Value> entry);
}