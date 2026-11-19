package de.umr.chronicledb.index.rtree.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.UpdateableIndex;
import de.umr.chronicledb.index.rtree.ndgeometry.NDCoordinate;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangleSerializer;
import de.umr.chronicledb.index.rtree.RTreeConfig;
import de.umr.chronicledb.index.rtree.overflowTreatment.RTreeOverflowTreatment;
import de.umr.chronicledb.index.rtree.pages.*;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeIndexEntry;
import de.umr.chronicledb.index.rtree.split.RStarRevisedSplit;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.raw.Block;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.function.Predicate;

/**
 * Implementation of an R-Tree
 *
 * @param <Value> The value type
 */
public abstract class AbstractRTree<Value> implements UpdateableIndex<NDRectangle, Value> {

    private static final Logger log = LogManager.getLogger();

    private final Lock rootLock;

    private final Object closeLock = new Object();
    private final ContainerStorage<RTreePage<Value>> storage;
    private final RTreeConfig<Value> config;
    private final RTreePageLimits<Value> pageLimits;
    private final RTreeOverflowTreatment<Value> overflowTreatment;
    private volatile boolean closed = false;
    private Long rootId;

    public AbstractRTree(RTreeConfig<Value> config, ContainerStorageConfig storageConfig, Lock rootLock) throws IOException {

        final RTreePageSerializer<Value> serializer = new RTreePageSerializer<>(config.getDimension(), config.getValueSerializer(), config.getKeyFunc());

        this.rootLock = rootLock;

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

        final int netSpace = config.getBlockSize() - RTreePageSerializer.PAGE_HEADER_SIZE - (config.getSplitter() instanceof RStarRevisedSplit ? config.getDimension() * Double.BYTES : 0);

        int serializedSize = (new NDRectangleSerializer(config.getDimension())).getSerializedSize();

        int maxIndexEntries = netSpace / (RTreePageSerializer.POINTER_SIZE + serializedSize);
        int minIndexEntries = maxIndexEntries / 5;

        int maxLeafEntries = netSpace / config.getValueSerializer().getSerializedSize();
        int minLeafEntries = maxLeafEntries / 5;

        this.pageLimits = new RTreePageLimits<>(minIndexEntries, maxIndexEntries, minLeafEntries, maxLeafEntries);

        this.overflowTreatment = RTreeOverflowTreatment.create(config.getOverflowTreatment(), config, pageLimits, storage, this);

        var con = storage.getContainer();

        if (con.getIds().hasNext()) {
            log.info("Loading existing RTree.");
            var rootBlock = con.get(0).map(Block::getBytes).orElseThrow(() -> new IOException("Did not find root block at index 0"));
            if (rootBlock.get() != 0) {
                rootId = rootBlock.getLong();
            }
        } else {
            log.info("Creating new RTree.");
            Block rb = config.getBlockFactory().create(config.getBlockSize());
            rb.getBytes().put((byte) 0).putLong(0L);
            if (con.insert(rb) != 0L) {
                throw new IOException("Container did not store root block at expected position (0).");
            }
        }
    }

    /**
     * Retrieves the page
     *
     * @param id The id of the block/page you want to read
     * @return RTreePage of the id at the given time
     * @throws IOException If the buffer has an error reading (for example when the ID is not valid)
     */
     public RTreePage<Value> getReadOnlyPageByID(Long id) throws IOException {
        var buffer = storage.getBuffer().getReadOnlyInstance(id).orElseThrow();
        var page = buffer.getValue();
        buffer.close();
        return page;
    }

    private boolean insertRek(RTreePage<Value> page, NDRectangle rect, Value value, int level) throws IOException {
        if (page.isLeaf()) {
            page.asLeaf().insert(value, rect);
            return true;
        } else {
            Long toInsertId = config.getChooseSubtree().chooseSubtree(this, page.asIndex(), config.getKeyFunc().apply(value), config.getKeyFunc());
            boolean[] result = {false};
            try (var r = storage.getBuffer().getWritableInstance(toInsertId).orElseThrow()) {
                r.modify(x -> {
                    if (insertRek(x, rect, value, level + 1)) {
                        if (x.overflows(pageLimits)) {
                            result[0] = overflowTreatment.treatOverflow(x, toInsertId, page, level);
                        } else {
                            result[0] = page.asIndex().updateEntry(toInsertId, x.getRectangle().copy());
                        }
                        return Buffer.ModResult.modified();
                    }
                    return Buffer.ModResult.unmodified();
                });
            }
            return result[0];
        }
    }

    @Override
    public void insert(Value value) throws IOException, IllegalStateException {
        ensureOpen();
        overflowTreatment.setupNextTreatment();
        insertPrivate(value);
    }

    private void insertPrivate(Value value) throws IOException, IllegalStateException {
        final NDRectangle rect = config.getKeyFunc().apply(value);

        try (var rl = getRootLock()) {
            if (!rl.getRoot().isPresent()) {
                RTreeLeafPage<Value> l = new RTreeLeafPage<>();
                l.setRectangle(rect.copy());
                l.insert(value, rect);
                try (var r = storage.getBuffer().attach(storage.getContainer().reserve(), l, false)) {
                    rootId = r.getKey();
                }
            } else {
                rl.getRoot().get().modify(r -> {
                    if (insertRek(r, rect, value, 1)) {
                        if (r.overflows(pageLimits)) {
                            // Split the current page and create a new root
                            var newPage = config.getSplitter().split(r, pageLimits, config.getKeyFunc());
                            var newId = storage.getContainer().reserve();
                            var newRootId = storage.getContainer().reserve();

                            RTreeIndexPage<Value> newRoot = new RTreeIndexPage<>();

                            // Set root rectangle
                            newRoot.setRectangle(r.getRectangle().copy());

                            newRoot.insert(rl.getRoot().get().getKey(), r.getRectangle().copy());
                            newRoot.insert(newId, newPage.getRectangle().copy());

                            if (config.getSplitter() instanceof RStarRevisedSplit) {
                                int dim = newPage.getRectangle().getDimension();
                                NDCoordinate centerCoordinate = new NDCoordinate(dim);
                                for (int i = 0; i < dim; i++) {
                                    centerCoordinate.setOrdinate(i, (r.getCenter().getOrdinate(i)
                                            + newPage.getCenter().getOrdinate(i)) / 2);
                                }
                                newRoot.setCenter(centerCoordinate);
                            }
                            // Attach new page and new root
                            storage.getBuffer().attach(newId, newPage, false).close();
                            storage.getBuffer().attach(newRootId, newRoot, false).close();

                            rootId = newRootId;
                        }
                        return Buffer.ModResult.modified();
                    }
                    return Buffer.ModResult.unmodified();
                });
            }
        }
    }

    @Override
    public Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException {
        ensureOpen();

        // Conceptually very similar to the get method. Only computeNext has been adjusted
        return new AbstractCursor<>() {

            private final Stack<KeyValue<NDRectangle, Long>> indexStack = new Stack<>();
            private final Stack<Value> leafStack = new Stack<>();

            @Override
            protected Optional<? extends Value> computeNext() throws IOException {
                while (!leafStack.isEmpty()) {
                    Value current = leafStack.pop();
                    if (predicate.test(current)) {
                        return Optional.of(current);
                    }
                }

                while (!indexStack.isEmpty()) {
                    var current = indexStack.pop();
                    var currentBuffer = storage.getBuffer().getReadOnlyInstance(current.getValue()).orElseThrow();
                    var currentPage = currentBuffer.getValue();
                    if (currentPage.isLeaf()) {
                        leafStack.addAll(currentPage.asLeaf().getValues());
                        currentBuffer.close();
                        return computeNext();
                    } else {
                        indexStack.addAll(currentPage.asIndex().getValues());
                        currentBuffer.close();
                    }
                }

                return Optional.empty();
            }

            @Override
            protected Optional<? extends Value> doOpen() throws IOException {
                var root = getRootReadOnly();
                if (!root.isPresent()) {
                    return Optional.empty();
                } else {
                    // Start with root in the index or in the leaf stack
                    var rootPage = root.get();
                    if (rootPage.getValue().isLeaf()) {
                        leafStack.addAll(rootPage.getValue().asLeaf().getValues());
                    } else {
                        indexStack.addAll(rootPage.getValue().asIndex().getValues());
                    }
                    rootPage.close();
                    return computeNext();
                }
            }

            @Override
            protected void doClose() {

            }
        };
    }

    @Override
    public Cursor<Value> get(NDRectangle rectangle) throws IllegalStateException, IOException {
        ensureOpen();

        return new AbstractCursor<>() {
            // A stack of that represent the multiple paths that can lead to valid leaves
            private final Stack<KeyValue<NDRectangle, Long>> indexStack = new Stack<>();

            // A stack that represents the current leaf that is being worked off
            private final Stack<Value> leafStack = new Stack<>();

            @Override
            protected Optional<? extends Value> computeNext() throws IOException {
                // First check the current leaf for new results
                while (!leafStack.isEmpty()) {
                    Value candidate = leafStack.pop();
                    if (config.getKeyFunc().apply(candidate).overlaps(rectangle)) {
                        return Optional.of(candidate);
                    }
                }

                // If the current leaf doesn't have any non-processed entries anymore: Find another leaf
                while (!indexStack.empty()) {
                    KeyValue<NDRectangle, Long> current = indexStack.pop();
                    var currentBuffer = storage.getBuffer().getReadOnlyInstance(current.getValue()).orElseThrow();
                    var currentPage = currentBuffer.getValue();
                    if (currentPage.getRectangle().overlaps(rectangle)) {
                        if (currentPage.isLeaf()) {
                            leafStack.addAll(currentPage.asLeaf().getValues());
                            currentBuffer.close();
                            return computeNext();
                        } else {
                            indexStack.addAll(currentPage.asIndex().getValues());
                        }
                    }
                    currentBuffer.close();
                }

                return Optional.empty();
            }

            @Override
            protected Optional<? extends Value> doOpen() throws IOException {
                var root = getRootReadOnly();
                if (!root.isPresent()) {
                    return Optional.empty();
                } else {
                    // Start with root in the index or in the leaf stack
                    var rootPage = root.get();
                    if (rootPage.getValue().isLeaf()) {
                        leafStack.addAll(rootPage.getValue().asLeaf().getValues());
                    } else {
                        indexStack.addAll(rootPage.getValue().asIndex().getValues());
                    }
                    rootPage.close();
                    return computeNext();
                }
            }

            @Override
            protected void doClose() {

            }
        };
    }

    @Override
    public void removeFirst(NDRectangle rectangle, Predicate<Value> predicate) throws IllegalStateException {
         throw new UnsupportedOperationException("Not implemented yet.");
    }

    /**
     * removes all Entries from tree which overlaps the rectangle and fulfills the predicate
     *
     * @param rectangle Overlap-rectangle
     * @param pred      The predicate
     * @throws IllegalStateException if tree is empty
     * @throws IOException           On storage error
     */
    @Override
    public void removeAll(NDRectangle rectangle, Predicate<Value> pred) throws IllegalStateException, IOException {
        ensureOpen();

        try (var rl = getRootLock()) {
            if (rl.getRoot().isPresent()) {
                HashMap<Integer, LinkedList<RTreeEntry<Value>>> entriesToReinsert = new HashMap<>(); //contains all index-entries + their level
                AtomicInteger levelShiftAtomic = new AtomicInteger();

                rl.getRoot().get().modify(x -> {
                    if (x.isLeaf()) {
                        if (x.asLeaf().deleteEntry(rectangle, pred, config.getKeyFunc())) {
                            if (x.getEntryCount() == 0) {
                                rootId = null;
                                return Buffer.ModResult.deleted();
                            }
                            reshapeRectangleOfPage(x);
                            if (config.getSplitter() instanceof RStarRevisedSplit)
                                x.initializeCenter();
                            return Buffer.ModResult.modified();
                        }
                        return Buffer.ModResult.unmodified();
                    } else {
                        if (removeRek(rectangle, pred, x, entriesToReinsert, 0)) {
                            if (x.getEntryCount() > 1) {
                                reshapeRectangleOfPage(x);
                                if (config.getSplitter() instanceof RStarRevisedSplit)
                                    x.initializeCenter();
                                return Buffer.ModResult.modified();
                            }
                            if (x.getEntryCount() == 1) {
                                rootId = x.asIndex().getEntries().iterator().next().asIndexEntry().getId();
                                levelShiftAtomic.getAndDecrement();
                                return Buffer.ModResult.deleted();
                            }
                            rootId = null;
                            return Buffer.ModResult.deleted();
                        }
                        return Buffer.ModResult.unmodified();
                    }
                });

                //Re insert index Entries
                //Case if root hadn't been deleted
                if (!entriesToReinsert.isEmpty()) {
                    Integer levelShift = levelShiftAtomic.get();
                    Integer lowestLevel = entriesToReinsert.keySet().stream().max(Integer::compareTo).get();
                    //Check if lowest level consist of Leaf entries. If yes, insert them later.
                    List<RTreeEntry<Value>> potentialLeafEntries = new LinkedList<>();
                    if (!entriesToReinsert.get(lowestLevel).isEmpty() &&
                            entriesToReinsert.get(lowestLevel).get(0).isLeafEntry())
                        potentialLeafEntries = entriesToReinsert.remove(lowestLevel);
                    LinkedList<RTreeEntry<Value>> unableToInsert = new LinkedList<>();
                    //Check if complete tree was deleted except entries that need to be reinserted
                    if (!(rootId == null)) {
                        for (Integer i : entriesToReinsert.keySet()) {
                            for (RTreeEntry<Value> indexEntry : entriesToReinsert.get(i)) {
                                if (insertIndexEntry(indexEntry.asIndexEntry(), i + levelShift, unableToInsert)) {
                                    levelShift++;
                                }
                            }
                        }
                        //root has been deleted insert every entry manually
                    } else {
                        for (Integer i : entriesToReinsert.keySet()) {
                            unableToInsert.addAll(entriesToReinsert.get(i));
                        }
                    }
                    //Index entries which could not be reinserted because tree was not high enough anymore
                    if (!unableToInsert.isEmpty())
                        insertEntriesFromAnIndex(unableToInsert);

                    //Re-insert all values collected while removing-operation into tree
                    while (!potentialLeafEntries.isEmpty()) {
                        insertPrivate(potentialLeafEntries.remove(0).asLeafEntry().getValue());
                    }
                }
            }
        }
    }


    /**
     * help method for remove
     *
     * @param rectangle           searches tree for entries that overlap the rectangle
     * @param pred                the predicate to remove an value from tree
     * @param page                currentpag
     * @param abandonedEntriesLevel removed Index-Page-Entries which couldnt be inserted into an sibiling because all siblings had been deleted
     * @param level               current level of tree
     * @return true if page underflows, false if not
     * @throws IOException On storage error
     */
    private boolean removeRek(NDRectangle rectangle, Predicate<Value> pred, RTreePage<Value> page,
                              HashMap<Integer, LinkedList<RTreeEntry<Value>>> abandonedEntriesLevel, Integer level) throws IOException {

        boolean[] returnValue = {false};
        if (page.isLeaf()) {
            return page.asLeaf().deleteEntry(rectangle, pred, config.getKeyFunc());
        } else {
            for (RTreeEntry<Value> entry : page.asIndex().getEntries()) {
                if (rectangle.overlaps(entry.getRectangle(config.getKeyFunc()))) {
                    try (var r = storage.getBuffer().getWritableInstance(entry.asIndexEntry().getId()).orElseThrow()) {
                        r.modify(childPage -> {
                            if (removeRek(rectangle, pred, childPage, abandonedEntriesLevel, level + 1)) {
                                if (childPage.underflows(pageLimits)) {
                                    abandonedEntriesLevel.putIfAbsent(level + 1, new LinkedList<>());
                                    abandonedEntriesLevel.get(level + 1).addAll(childPage.getEntries());
                                    page.asIndex().deleteEntry(entry.asIndexEntry().getId());
                                    returnValue[0] = true;
                                    return Buffer.ModResult.deleted();
                                }
                                //Case if entries from child-node were removed
                                NDRectangle childRec = childPage.getRectangle();
                                double area = childRec.getArea();
                                reshapeRectangleOfPage(childPage);
                                entry.asIndexEntry().setRectangle(childPage.getRectangle());
                                returnValue[0] = area != childPage.getRectangle().getArea() || returnValue[0];
                                if (config.getSplitter() instanceof RStarRevisedSplit)
                                    childPage.initializeCenter();
                                return Buffer.ModResult.modified();
                            }
                            return Buffer.ModResult.unmodified();
                        });
                    }
                }
            }
        }
        return returnValue[0];
    }

    /**
     * inserts every values containing in a removed subtree from original tree into the tree. Is used for remove-algorithm
     *
     * @param indexEntries all index-entries which values need to be reinserted
     * @throws IOException On storage error
     */
    private void insertEntriesFromAnIndex(LinkedList<RTreeEntry<Value>> indexEntries) throws IOException {

        LinkedList<Value> allValues = new LinkedList<>();

        //If an index-Entry couldnt be reinserted all corresponding values get reinserted
        while (!indexEntries.isEmpty()) {
            Long nextId = indexEntries.removeFirst().asIndexEntry().getId();
            var r = storage.getBuffer().getWritableInstance(nextId).orElseThrow();
            r.modify(page -> {
                if (page.isLeaf())
                    allValues.addAll(page.asLeaf().getValues());
                else
                    indexEntries.addAll(page.getEntries());
                return Buffer.ModResult.deleted();
            });
            r.close();
        }
        //reinsert all collected values
        while (!allValues.isEmpty()) {
            insert(allValues.remove());
        }
    }


    /**
     * inserts an Indexentry after remove-operation into the tree in the correct level. Is used for remove Algorithm
     *
     * @param indexEntry,    the indexentry to insert
     * @param levelToInsert  the level to insert the index
     * @param unableToInsert
     * @throws IOException On storage error
     */
    private boolean insertIndexEntry(RTreeIndexEntry<Value> indexEntry, Integer levelToInsert,
                                     LinkedList<RTreeEntry<Value>> unableToInsert) throws IOException {

        AtomicBoolean heightenTree = new AtomicBoolean(false);

        try (var rl = getRootLock()) {
            if (!rl.getRoot().isPresent()) {
                LinkedList<RTreeEntry<Value>> list = new LinkedList<>();
                list.add(indexEntry);
                insertEntriesFromAnIndex(list);
            } else {
                rl.getRoot().get().modify(rootPage -> {

                    if (rootPage.isLeaf()) {
                        unableToInsert.add(indexEntry);
                        return Buffer.ModResult.unmodified();
                    }
                    //case can happen if enough entries got deleted, so the root only had one child left -> Height of tree is reduced by one -> now entries for level one need to be reinserted into level zero (root)
                    if (levelToInsert == 0) {
                        rootPage.insert(indexEntry, config.getKeyFunc());
                        if (rootPage.overflows(pageLimits)) {
                            createNewRoot(rootPage);
                            heightenTree.set(true);
                        }
                        return Buffer.ModResult.modified();
                    }
                    //case if root is not a leaf -> find right position in tree to reinsert index-entries
                    Long childId = config.getChooseSubtree().chooseSubtree(this, rootPage.asIndex(), indexEntry.getRectangle(), config.getKeyFunc());
                    var r = storage.getBuffer().getWritableInstance(childId).orElseThrow();
                    r.modify(childPage -> {
                        if (insertIndexEntriesRek(childPage, indexEntry, levelToInsert, 1, unableToInsert)) {
                            if (childPage.overflows(pageLimits)) {
                                //if child overflows
                                RTreeIndexPage<Value> newPage = config.getSplitter().split(childPage, pageLimits, config.getKeyFunc()).asIndex();
                                Long newId = storage.getContainer().reserve();
                                storage.getBuffer().attach(newId, newPage, false).close();
                                rootPage.asIndex().insert(newId, newPage.getRectangle().copy());
                                rootPage.asIndex().updateEntry(childId, childPage.getRectangle());
                                return Buffer.ModResult.modified();
                            }
                            rootPage.asIndex().updateEntry(childId, childPage.getRectangle().copy());
                            return Buffer.ModResult.modified();
                        }
                        return Buffer.ModResult.unmodified();
                    });
                    r.close();
                    if (rootPage.overflows(pageLimits)) {
                        createNewRoot(rootPage);
                        heightenTree.set(true);
                        return Buffer.ModResult.modified();
                    }
                    return Buffer.ModResult.modified();
                });
            }
        }
        return heightenTree.get();
    }

    /**
     * helpmethod for insertIndexEntries
     *
     * @return 0 if tree isnt high enough for entry, 1 if inserted without overflow, 2 if inserted with overflow
     * @throws IOException On storage error
     */
    private boolean insertIndexEntriesRek(RTreePage<Value> page, RTreeIndexEntry<Value> entry, Integer levelToInsert,
                                          Integer currentLevel, LinkedList<RTreeEntry<Value>> unableToInsert) throws IOException {

        boolean[] result = {false};
        //case if tree isnt high enough for index-entry
        if (page.isLeaf()) {
            unableToInsert.add(entry);
            return false;
        }
        //case if index-Entry is inserted into tree
        if (Objects.equals(levelToInsert, currentLevel)) {
            page.insert(entry, config.getKeyFunc());
            return true;
        }
        Long id = config.getChooseSubtree().chooseSubtree(this, page.asIndex(), entry.getRectangle(), config.getKeyFunc());
        var r = storage.getBuffer().getWritableInstance(id).orElseThrow();
        r.modify(childPage -> {
            //if child overflows
            if (insertIndexEntriesRek(childPage, entry, levelToInsert, currentLevel + 1, unableToInsert)) {
                if (childPage.overflows(pageLimits)) {
                    //if inserting Index-Entry causes child to overflow
                    RTreeIndexPage<Value> newPage = config.getSplitter().split(childPage, pageLimits, config.getKeyFunc()).asIndex();
                    Long newId = storage.getContainer().reserve();

                    page.asIndex().insert(newId, newPage.getRectangle().copy());
                    page.asIndex().updateEntry(id, childPage.getRectangle().copy());

                    storage.getBuffer().attach(newId, newPage, false).close();
                    result[0] = true;
                    return Buffer.ModResult.modified();
                }
                result[0] = page.asIndex().updateEntry(id, childPage.getRectangle().copy());
                return Buffer.ModResult.modified();
            }
            return Buffer.ModResult.unmodified();
        });
        r.close();
        return result[0];
    }


    /**
     * reshapes the recantgle of a page after deletion operation
     *
     * @param page the page which rectangle needs to be reshaped
     */
    private void reshapeRectangleOfPage(RTreePage<Value> page) {
        if (page.getEntryCount() == 0)
            return;
        Iterator<RTreeEntry<Value>> iterator = page.getEntries().iterator();
        page.setRectangle(iterator.next().getRectangle(config.getKeyFunc()).copy());
        while (iterator.hasNext())
            page.getRectangle().reshapeRectangle(iterator.next().getRectangle(config.getKeyFunc()));
    }

    /**
     * splits the root and creates a new one
     *
     * @param rootPage, the root page
     * @throws IOException On storage error
     */
    private void createNewRoot(RTreePage<Value> rootPage) throws IOException {
        RTreeIndexPage<Value> newRoot = new RTreeIndexPage<>();
        RTreeIndexPage<Value> newPage = config.getSplitter().split(rootPage, pageLimits, config.getKeyFunc()).asIndex();

        Long idForNewPage = storage.getContainer().reserve();
        Long idForNewRoot = storage.getContainer().reserve();

        newRoot.insert(idForNewPage, newPage.getRectangle().copy());
        newRoot.insert(rootId, rootPage.getRectangle().copy());

        if (config.getSplitter() instanceof RStarRevisedSplit)
            newRoot.initializeCenter();

        storage.getBuffer().attach(idForNewPage, newPage, false).close();
        storage.getBuffer().attach(idForNewRoot, newRoot, false).close();

        rootId = idForNewRoot;
    }

    @Override
    public void updateFirst(Value newValue, Predicate<Value> predicate) {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    @Override
    public void updateAll(Value newValue, Predicate<Value> pred) throws IllegalStateException, IOException {
        //very inefficient
        ensureOpen();

        var root = getRootReadOnly();
        if (root.isPresent()) {
            var rootBuffer = root.get();
            var searchRectangle = rootBuffer.getValue().getRectangle().copy();
            rootBuffer.close();

            int countBefore = size();
            // remove all entries that fit the predicate (as the searchRectangle encompasses all entries)
            removeAll(searchRectangle, pred);
            int countAfter = size();

            // for each removed entry: insert one newValue into the tree
            for (int i = 0; i < (countBefore - countAfter); i++) {
                insert(newValue);
            }
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (closeLock) {
            if (closed)
                return;
            closed = true;

            var rootBlock = storage.getContainer().get(0).orElseThrow();
            if (rootId == null) {
                rootBlock.getBytes().put((byte) 0).putLong(0);
            } else {
                rootBlock.getBytes().put((byte) 1).putLong(rootId);
            }

            this.storage.getContainer().update(0, rootBlock);
            this.storage.getBuffer().close();
            this.storage.getContainer().close();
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
            throw new IllegalStateException("Operation not permitted on closed RTree.");
    }

    private int countEntriesOfSubtree(Long id) throws IOException {
        var buffer = storage.getBuffer().getReadOnlyInstance(id).orElseThrow();
        var page = buffer.getValue();
        buffer.close();

        if (page.isLeaf()) {
            return page.getEntryCount();
        } else {
            int count = 0;
            for (var entry : page.asIndex()) {
                count += countEntriesOfSubtree(entry.getValue());
            }
            return count;
        }
    }

    /**
     * Determines the amount of values that reside in leaf pages in the tree
     *
     * @return the total amount of values that are in the tree
     */
    public int size() throws IOException {
        var root = getRootReadOnly();
        if (root.isPresent()) {
            var rootBuffer = root.get();
            Long id = root.get().getKey();
            rootBuffer.close();
            return countEntriesOfSubtree(id);
        } else {
            return 0;
        }
    }



    private Optional<Buffer.ReadOnly<Long, RTreePage<Value>>> getRootReadOnly() throws IOException {
        try {
            rootLock.lock();
            if (rootId == null)
                return Optional.empty();
            else
                return storage.getBuffer().getReadOnlyInstance(rootId);
        } finally {
            rootLock.unlock();
        }

    }

    private LongRootLock getRootLock() throws IOException {
        rootLock.lock();

        return new LongRootLock(rootId == null ? null : storage.getBuffer().getWritableInstance(rootId).orElseThrow());
    }

    private class LongRootLock implements AutoCloseable {

        private final Buffer.Writable<Long, RTreePage<Value>> root;

        public LongRootLock(Buffer.Writable<Long, RTreePage<Value>> root) {
            this.root = root;
        }

        Optional<Buffer.Writable<Long, RTreePage<Value>>> getRoot() {
            return Optional.ofNullable(root);
        }

        @Override
        public void close() {
            getRoot().ifPresent(Buffer.Writable::close);
            rootLock.unlock();
        }
    }
}
