package de.umr.chronicledb.index.bplus.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.OrderedIndex;
import de.umr.chronicledb.index.UpdateableIndex;
import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.pages.*;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.raw.Block;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.locks.Lock;
import java.util.function.Predicate;

/**
 * Implementation of a B+-Tree.
 *
 * @param <Key>   The key type, used to access the entries
 * @param <Value> The value type
 */
public abstract class AbstractBPlusTree<Key extends Comparable<Key>, Value>
        implements OrderedIndex<Key, Value>, UpdateableIndex<Key, Value> {

	private static final Logger log			= LogManager.getLogger();

	private final Lock rootLock;

    private final Object closeLock = new Object();

    private volatile boolean closed = false;

    private final BPlusConfig<Key, Value> config;

    private final BPlusPageLimits<Key, Value> pageLimits;

    private final ContainerStorage<BPlusPage<Key,Value>> storage;

    private Long rootId = null;
    private Key minKey = null;
    private Key maxKey = null;


    public AbstractBPlusTree(BPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig, Lock rootLock) throws IOException {

        this.rootLock = rootLock;

        final BPlusPageSerializer<Key,Value> serializer = new BPlusPageSerializer<>(
                config.getValueDescription().getKeySerializer(),
                config.getValueDescription().getValueSerializer());



        this.config = config;
        this.storage = storageConfig.createStorage(
                config.getDirectory(),
                config.getName(),
                config.getBlockFactory(),
                config.getBlockSize(),
                config.getBufferSize(),
                x -> serializer.deserialize(x.getBytes()),
                x -> {
                    Block block = config.getBlockFactory().create(config.getBlockSize());
                    serializer.serialize(x, block.getBytes());
                    return block;
                }
        );

        final int netSpace = config.getBlockSize() - BPlusPageSerializer.PAGE_HEADER_SIZE;

        int maxLeafEntries = netSpace / config.getValueDescription().getValueSerializer().getSerializedSize();
        int minLeafEntries = maxLeafEntries / 2;

        int maxIndexEntries = netSpace / (config.getValueDescription().getKeySerializer().getSerializedSize() + BPlusPageSerializer.POINTER_SIZE);
        int minIndexEntries = maxIndexEntries / 2;

        this.pageLimits = new BPlusPageLimits<>(minIndexEntries, maxIndexEntries, minLeafEntries, maxLeafEntries);

        // Read-Out root id if present
		var con = storage.getContainer();

		// We have a root block
		if ( con.getIds().hasNext() ) {
			log.info("Loading existing BPlusTree.");
			var rootBlock = con.get(0).map(Block::getBytes).orElseThrow( () -> new IOException("Did not find root block at index 0"));
			if ( rootBlock.get() != 0 ) {
				rootId = rootBlock.getLong();
			}
		}
		else {
			log.info("Creating new BPlusTree.");
			Block rb = config.getBlockFactory().create(config.getBlockSize());
			rb.getBytes().put((byte) 0).putLong(0L);
			if ( con.insert(rb) != 0L ) {
				throw new IOException("Container did not store root block at expected position (0).");
			}
		}

		// Determine min and max keys
		if ( rootId != null ) {
			var p = storage.getBuffer().getReadOnlyInstance(rootId).orElseThrow(() -> new IOException("Root node not found in block " + rootId));
			maxKey = p.getValue().getMaxKey(config.getValueDescription());
			while ( !p.getValue().isLeaf() ) {
				var childId = p.getValue().asIndex().getValues().get(0).getValue();
				var tmp = storage.getBuffer().getReadOnlyInstance(childId).orElseThrow(() -> new IOException("Tree inconsistent. Could not follow link to node " + childId));
				p.close();
				p = tmp;
			}
			minKey = config.getValueDescription().getKeyFunc().apply(p.getValue().asLeaf().iterator().next());
			p.close();
		}
    }

    /**
     * {@inheritDoc}
     */
    public void close() throws IOException {
        synchronized (closeLock) {
            if (closed)
                return;
            closed = true;

            var rootBlock = storage.getContainer().get(0).orElseThrow();
            if ( rootId == null )
            	rootBlock.getBytes().put((byte)0).putLong(0);
            else {
                rootBlock.getBytes().put((byte) 1).putLong(rootId);
            }

            this.storage.getContainer().update(0,rootBlock);
            this.storage.getBuffer().close();
            this.storage.getContainer().close();
        }
    }

    public void delete() throws IOException {
        if (closed) {
            this.storage.getContainer().delete();
        }
    }

    @Override
    public boolean isOpen() {
        return !closed;
    }

    /**
     * Ensures that the container is open.
     *
     * @throws IllegalStateException If this container is closed already.
     */
    private void ensureOpen() {
        if (closed)
            throw new IllegalStateException("Operation not permitted on closed TABPlusTree.");
    }

    @Override
    public Optional<Range<Key>> getKeyRange() {
        ensureOpen();
        if ( minKey == null )
        	return Optional.empty();

        else
        	return Optional.of(new Range<>(minKey, maxKey, true, true));
    }

    private Optional<Buffer.ReadOnly<Long, BPlusPage<Key,Value>>> getRootReadOnly() throws IOException {
        try {
            rootLock.lock();
            if ( rootId == null )
                return Optional.empty();
            else
                return storage.getBuffer().getReadOnlyInstance(rootId);
        } finally {
            rootLock.unlock();
        }

    }

    private Optional<Buffer.Writable<Long, BPlusPage<Key,Value>>> getRootWritable() throws IOException {
        try {
            rootLock.lock();
            if ( rootId == null )
                return Optional.empty();
            else
                return storage.getBuffer().getWritableInstance(rootId);
        } finally {
            rootLock.unlock();
        }

    }


    private LongRootLock getRootLock() throws IOException {
        rootLock.lock();

        return new LongRootLock( rootId == null ? null : storage.getBuffer().getWritableInstance(rootId).orElseThrow() );
    }


    private boolean insertRek(BPlusPage<Key, Value> page, final Key key, final Value value) throws IOException {
        // We are at the leaf-level
        if (page.isLeaf()) {
            page.asLeaf().insert(value, config.getValueDescription());
            return true;
        } else {
            boolean[] result = {false};

            var ip = page.asIndex();
            for (ListIterator<KeyValue<Key, Long>> li = ip.iterator(); li.hasNext(); ) {
                final KeyValue<Key, Long> child = li.next();
                // Found insert position (First child with key >= insert key)
                if (child.getKey().compareTo(key) >= 0 || !li.hasNext()) {

                    try (var p = storage.getBuffer().getWritableInstance(child.getValue()).orElseThrow()) {
                        p.modify(cp -> {
                            if (insertRek(cp, key, value)) {
                                // Overflow -> Split
                                if (cp.overflows(pageLimits)) {
                                    var newChild = cp.split();
                                    // Create links -- new child
                                    newChild.setNextId(cp.getNextId());

                                    long newId = storage.getContainer().reserve();
                                    // Attach new child
                                    storage.getBuffer().attach(newId, newChild, false).close();

                                    // Adjust max key of old child
                                    li.set(new KeyValue<>(cp.getMaxKey(config.getValueDescription()), child.getValue()));
                                    // Add new index entry
                                    li.add(new KeyValue<>(newChild.getMaxKey(config.getValueDescription()), newId));

                                    // self
                                    cp.setNextId(OptionalLong.of(newId));

                                    // Self was changed
                                    result[0] = true;
                                }
                                // New Max-Key
                                else if (key.compareTo(child.getKey()) > 0) {
                                    li.set(new KeyValue<>(key, child.getValue()));
                                    result[0] = true;

                                }
                                return Buffer.ModResult.modified();
                            } else {
                                return Buffer.ModResult.unmodified();
                            }
                        });
                    }
                    // Inserted successfuly
                    break;
                }
            }
            return result[0];
        }
    }

    @Override
    public void insert(Iterator<Value> values, boolean sorted) throws IOException, IllegalStateException {
        if (!values.hasNext()) return;
        if (!sorted) {
            while (values.hasNext()) {
                insert(values.next());
            }
        } else {
            bulkInsert(values);
        }
    }

    private long persistAndGetNextId(KeyValue<Long, BPlusPage<Key, Value>> toPersist) throws IOException {
        final long nextId = storage.getContainer().reserve();
        toPersist.getValue().setNextId(OptionalLong.of(nextId));
        storage.getBuffer().attach(toPersist.getKey(), toPersist.getValue(), false).close();
        return nextId;
    }

    private void bulkInsert(Iterator<Value> values) throws IOException {
        ensureOpen();
        try (var rl = getRootLock()) {
            if (!rl.getRoot().isPresent()) {
                final List<KeyValue<Long, BPlusPage<Key, Value>>> flank = new ArrayList<>();
                insertIntoFlank(values, flank);
                persistFlank(flank);
            } else {
                while (values.hasNext()) {
                    insert(values.next());
                }
            }
        }
    }

    private void insertIntoFlank(Iterator<Value> values, List<KeyValue<Long, BPlusPage<Key, Value>>> flank) throws IOException {
        BPlusLeafPage<Key, Value> currentLeaf = new BPlusLeafPage<>();
        flank.add(new KeyValue<>(storage.getContainer().reserve(), currentLeaf));

        while (values.hasNext()) {
            var next = values.next();
            if (minKey == null) minKey = config.getValueDescription().getKeyFunc().apply(next);
            maxKey = config.getValueDescription().getKeyFunc().apply(next);
            if (currentLeaf.getEntryCount() == pageLimits.getMaxLeafEntries()) {
                currentLeaf = new BPlusLeafPage<>();
                final var oldPage = flank.get(0);
                flank.set(0, new KeyValue<>(persistAndGetNextId(oldPage), currentLeaf));
                KeyValue<Key, Long> newIndexEntry = new KeyValue<>(oldPage.getValue().getMaxKey(config.getValueDescription()), oldPage.getKey());
                for (int i = 1; i < flank.size() && newIndexEntry != null; ++i) {
                    final var page = flank.get(i);
                    var indexPage = page.getValue().asIndex();
                    final var toInsert = newIndexEntry;
                    if (indexPage.getEntryCount() == pageLimits.getMaxIndexEntries()) {
                        indexPage = new BPlusIndexPage<>();
                        flank.set(i, new KeyValue<>(persistAndGetNextId(page), indexPage));
                        newIndexEntry = new KeyValue<>(page.getValue().getMaxKey(config.getValueDescription()), page.getKey());
                    } else {
                        newIndexEntry = null;
                    }
                    indexPage.getValues().add(toInsert);
                }
                if (newIndexEntry != null) {
                    final var newRoot = new BPlusIndexPage<Key, Value>();
                    newRoot.getValues().add(newIndexEntry);
                    flank.add(new KeyValue<>(storage.getContainer().reserve(), newRoot));
                }
            }
            currentLeaf.insert(next, config.getValueDescription());
        }
    }

    private void persistFlank(List<KeyValue<Long, BPlusPage<Key, Value>>> flank) throws IOException {
        List<KeyValue<Key, Long>> indexEntries = flank.isEmpty() ?
                List.of() :
                List.of(new KeyValue<>(flank.get(0).getValue().getMaxKey(config.getValueDescription()), flank.get(0).getKey()));

        for (int i = 1; i < flank.size(); ++i) {
            var childPage = flank.get(i - 1);
            storage.getBuffer().attach(childPage.getKey(), childPage.getValue(), false).close();
            final var page = flank.get(i);
            var indexPage = page.getValue().asIndex();
            final var toInsert = indexEntries;
            if (indexPage.getEntryCount() + toInsert.size() > pageLimits.getMaxIndexEntries()) {
                indexPage = new BPlusIndexPage<>();
                final long nextId = persistAndGetNextId(page);
                flank.set(i, new KeyValue<>(nextId, indexPage));
                indexPage.getValues().addAll(toInsert);
                indexEntries = List.of(
                        new KeyValue<>(page.getValue().getMaxKey(config.getValueDescription()), page.getKey()),
                        new KeyValue<>(indexPage.getMaxKey(config.getValueDescription()), nextId)
                );
            } else {
                indexPage.getValues().addAll(toInsert);
                indexEntries = List.of(new KeyValue<>(page.getValue().getMaxKey(config.getValueDescription()), page.getKey()));
            }
        }

        final var remainingPage = flank.get(flank.size() - 1);
        storage.getBuffer().attach(remainingPage.getKey(), remainingPage.getValue(), false).close();
        if (indexEntries.size() > 1) {
            final var newRoot = new BPlusIndexPage<Key, Value>();
            newRoot.getValues().addAll(indexEntries);
            final long newId = storage.getContainer().reserve();
            storage.getBuffer().attach(newId, newRoot, false).close();
            rootId = newId;
        } else {
            rootId = remainingPage.getKey();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(Value value) throws IOException, IllegalStateException {
        ensureOpen();
        final Key key = config.getValueDescription().getKeyFunc().apply(value);

        try ( var rl = getRootLock() ) {
            if ( !rl.getRoot().isPresent() ) {
                BPlusLeafPage<Key, Value> l = new BPlusLeafPage<>();
                l.insert(value, config.getValueDescription());
                try (var r = storage.getBuffer().attach(storage.getContainer().reserve(), l, false)) {
                    rootId = r.getKey();
                    minKey = maxKey = key;
                }
            }
            else {
                rl.getRoot().get().modify(
                    r -> {
                        if (insertRek(r, key, value)) {
                            if (r.overflows(pageLimits)) {
                                var newSibling = r.split();
                                var newId = storage.getContainer().reserve();
                                var newRootId = storage.getContainer().reserve();

                                BPlusIndexPage<Key, Value> newRoot = new BPlusIndexPage<>();
                                newRoot.getValues().add(new KeyValue<>(r.getMaxKey(config.getValueDescription()), rl.getRoot().get().getKey()));
                                newRoot.getValues().add(new KeyValue<>(newSibling.getMaxKey(config.getValueDescription()), newId));

                                // Attach new Sibling
                                storage.getBuffer().attach(newId, newSibling, false).close();

                                // Attach new root
                                storage.getBuffer().attach(newRootId, newRoot, false).close();
                                rootId = newRootId;

                                // Forward Link of old root
                                r.setNextId(OptionalLong.of(newId));
                            }
                            return Buffer.ModResult.modified();
                        } else {
                            return Buffer.ModResult.unmodified();
                        }
                    }
                );
                if (minKey.compareTo(key) > 0) {
                    minKey = key;
                } else if (maxKey.compareTo(key) < 0 ) {
                    maxKey = key;
                }
            }

        }
    }

    private boolean removeRek(BPlusPage<Key, Value> page, final Key key, final Predicate<Value> predicate, Mutable<Key> newMinKey, boolean removeAll) throws IOException {
        // We are at the leaf-level
        if (page.isLeaf()) {
            boolean result =  page.asLeaf().remove(key, predicate, config.getValueDescription(), removeAll);
            if ( !page.isEmpty() && newMinKey.isEmpty() ) {
                newMinKey.set(config.getValueDescription().getKeyFunc().apply(page.asLeaf().getValues().get(0)));
            }
            return result;
        }
        // Index node
        else {
            boolean[] result = {false};

            var ip = page.asIndex();

            Mutable<Boolean> wasSuccessful = removeAll ? null : new Mutable<>(false);

            // Loop entries
            for (ListIterator<KeyValue<Key, Long>> li = ip.iterator(); li.hasNext(); ) {
                final KeyValue<Key, Long> child = li.next();
                // Found remove position
                final int keyCmp = child.getKey().compareTo(key);

                if (keyCmp >= 0 || !li.hasNext()) {
                    // Fetch child
                    try (var p = storage.getBuffer().getWritableInstance(child.getValue()).orElseThrow()) {
                        p.modify(cp -> {
                            // Proceed recursively
                            if (removeRek(cp, key, predicate, newMinKey, removeAll)) {
                                if (!removeAll) wasSuccessful.set(true);
                                // cp is empty -> delete
                                if ( cp.isEmpty() ) {
                                    result[0] = true;
                                    li.remove();
                                    return Buffer.ModResult.deleted();
                                }
                                else {
//                                    TODO:
//                                    if ( cp.underflows(pageLimits) ) {
//                                    }

                                    // Check for new max-key
                                    var mk = cp.getMaxKey(config.getValueDescription());
                                    if ( mk.compareTo(child.getKey()) != 0 ) {
                                        li.set( new KeyValue<>(mk, child.getValue()));
                                        result[0] = true;
                                    }
                                    return Buffer.ModResult.modified();
                                }
                            } else {
                                return Buffer.ModResult.unmodified();
                            }
                        });
                    }
                }
                // Break loop, if this was definitely the last child which could contain keys
                // or the single entry to be removed was found
                if ( keyCmp > 0 || (!removeAll && wasSuccessful.get()))
                    break;
            }
            return result[0];
        }
    }

    @Override
    public void updateFirst(Value newValue, Predicate<Value> pred) throws IllegalStateException, IOException {
        updateInternal(newValue, pred, false);
    }

    @Override
    public void updateAll(Value newValue, Predicate<Value> pred) throws IllegalStateException, IOException {
        updateInternal(newValue, pred, true);
    }

    @Override
    public void removeFirst(Key key, Predicate<Value> pred) throws IllegalStateException, IOException {
        removeInternal(key, pred, false);
    }

    @Override
    public void removeAll(Key key, Predicate<Value> pred) throws IllegalStateException, IOException {
        removeInternal(key, pred, true);
    }

    private void removeInternal(Key key, Predicate<Value> pred, boolean removeAll) throws IllegalStateException, IOException {
        ensureOpen();
        try ( var rl = getRootLock() ) {
            if ( !rl.getRoot().isPresent() || minKey.compareTo(key) > 0 || maxKey.compareTo(key) < 0 )
                return;

            final Mutable<Key> newMinKey = new Mutable<>();
            final boolean isMinKey = key.compareTo(minKey) == 0;
            rl.getRoot().get().modify(r -> {
                try {
                    if (removeRek(r, key, pred, newMinKey, removeAll)) {
                        if (r.isEmpty()) {
                            rootId = null;
                            minKey = maxKey = null;
                            return Buffer.ModResult.deleted();
                        } else if (!r.isLeaf() && r.getEntryCount() == 1) {
                            var ie = r.asIndex().iterator().next();
                            maxKey = ie.getKey();
                            rootId = ie.getValue();
                            return Buffer.ModResult.deleted();
                        } else {
                            maxKey = r.getMaxKey(config.getValueDescription());
                            return Buffer.ModResult.modified();
                        }
                    } else {
                        return Buffer.ModResult.unmodified();
                    }
                }
                finally {
                    if ( isMinKey && !newMinKey.isEmpty() )
                        minKey = newMinKey.get();
                }
            });
        }
    }

    private void updateInternal(Value newValue, Predicate<Value> pred, boolean updateAll) throws IllegalStateException, IOException {
        ensureOpen();

        // We do no latch-coupling here, since this operation cannot modify the structure of the tree.
        final Key key = config.getValueDescription().getKeyFunc().apply(newValue);

        var ro = getRootWritable();

        if ( ro.isPresent() && (minKey.compareTo(key) > 0 || maxKey.compareTo(key) < 0) ) {
            ro.get().close();
        }
        else if ( ro.isPresent() ){
            var node = ro.orElseThrow();
            while (!node.get(BPlusPage::isLeaf)) {
                KeyValue<Key, Long> ie = node.get(p -> p.asIndex().find(key));
                node.close();
                node = storage.getBuffer().getWritableInstance(ie.getValue()).orElseThrow();
            }

            Mutable<Boolean> wasSuccessful = updateAll ? null : new Mutable<>(false);
            // Maybe the key spans over to the next neighbor
            while (node != null) {
                node.modify(p -> {
                        boolean res = p.asLeaf().update(newValue, pred, config.getValueDescription(), updateAll);
                        if (!updateAll && res) wasSuccessful.set(true);
                        return res ? Buffer.ModResult.modified() : Buffer.ModResult.unmodified();
                    }
                );

                // Next sibling?
                var next = node.get(BPlusPage::getNextId);
                boolean spanNext = node.get(n -> n.getMaxKey(config.getValueDescription())).compareTo(key) <= 0 && (updateAll || !wasSuccessful.get());
                node.close();

                if (next.isPresent() && spanNext) {
                    node = storage.getBuffer().getWritableInstance(next.getAsLong()).orElseThrow();
                } else {
                    node = null;
                }
            }

        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(final Range<Key> keyRange, Predicate<Value> predicate) throws IOException {
        ensureOpen();

        return new AbstractCursor<>() {
            private Buffer.ReadOnly<Long, BPlusPage<Key, Value>> currentLeaf;
            private Cursor<Value> currentIterator;

            @Override
            protected Optional<Value> computeNext() throws IOException {
                while (!currentIterator.hasNext()) {
                    // GO TO NEXT NEIGHBOR
                    if (currentLeaf.getValue().getNextId().isPresent() && keyRange.contains(currentLeaf.getValue().getMaxKey(config.getValueDescription()))) {
                        var tmp = storage.getBuffer().getReadOnlyInstance(currentLeaf.getValue().getNextId().getAsLong()).orElseThrow();
                        currentLeaf.close();
                        currentLeaf = tmp;
                        currentIterator.close();
                        // Skip range check
                        if (keyRange.contains(currentLeaf.getValue().getMaxKey(config.getValueDescription())))
                            currentIterator = currentLeaf.getValue().asLeaf().filter(predicate).open();
                        else
                            currentIterator = currentLeaf.getValue().asLeaf().filter(keyRange, predicate, config.getValueDescription()).open();
                    } else {
                        return Optional.empty();
                    }
                }
                return Optional.of(currentIterator.next());
            }

            @Override
            protected Optional<Value> doOpen() throws IOException {
                // Obtain the root and check key-range
                var root = getRootReadOnly();
                if ( !root.isPresent() )
                    return Optional.empty();
                else if ( keyRange.isDisjointTo(getKeyRange().orElseThrow()) ) {
                    root.orElseThrow().close();
                    return Optional.empty();
                }

                // Down the tree
                currentLeaf = root.get();
                while (!currentLeaf.getValue().isLeaf()) {
                    BPlusIndexPage<Key, Value> i = currentLeaf.getValue().asIndex();
                    var tmp = storage.getBuffer().getReadOnlyInstance(i.find(keyRange.getLower()).getValue()).orElseThrow();
                    currentLeaf.close();
                    currentLeaf = tmp;
                }

                // Current is leaf
                currentIterator = currentLeaf.getValue().asLeaf().filter(keyRange, predicate, config.getValueDescription()).open();
                return computeNext();
            }

            @Override
            protected void doClose() {
                if (currentLeaf != null)
                    currentLeaf.close();
            }
        };
    }


    private class LongRootLock implements AutoCloseable {

        private final Buffer.Writable<Long,BPlusPage<Key,Value>> root;

        public LongRootLock(Buffer.Writable<Long, BPlusPage<Key, Value>> root) {
            this.root = root;
        }

        Optional<Buffer.Writable<Long,BPlusPage<Key,Value>>> getRoot() {
            return Optional.ofNullable(root);
        }

        @Override
        public void close() {
            getRoot().ifPresent(Buffer.Writable::close);
            rootLock.unlock();
        }
    }
}
