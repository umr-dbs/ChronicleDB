package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.ClusteredIndex;
import de.umr.chronicledb.index.DirectAccess;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.pages.CacheEntry;
import de.umr.chronicledb.index.skiplist.pages.PageEntry;
import de.umr.chronicledb.index.skiplist.pages.SkipListPage;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.container.Container;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

public abstract class AbstractFrugalSkipList<Key extends Comparable<Key>, Value>
        implements ClusteredIndex<Key, Value>, DirectAccess<Value> {


    /**
     * Creates a new and empty page.
     *
     * @param prev   The id of the previous node on the same level (if any),
     * @param config The skipList configuration.
     * @return A new and empty page for the given level
     */
    static <Key extends Comparable<Key>, Value> SkipListPage<Key, Value> newPage(OptionalLong prev,
                                                                                 SkipListConfig<Key, Value> config) {
        SkipListPage<Key, Value> result = SkipListPage.create(config, config.getSpare());
        result.setPrev(prev);
        return result;
    }

    private static final Logger log = LogManager.getLogger();

    private final Object closeLock = new Object();
    private volatile boolean closed = false;

    protected final SkipListConfig<Key, Value> config;

    final ContainerStorage<SkipListPage<Key, Value>> storage;
    private final Container container;
    private final Buffer<Long, SkipListPage<Key, Value>> buffer;

    private final IndexModificationCallback<Value> callback;
    private final SkipListLoader<Key, Value> loader;

    private final HashMap<String, HeadIndexEntry<Value>> headIndex;

    final HashMap<String, Stack<Ridgy>> frugalPointers;

    PageEntry<Key, Value> pageInBuffer;

    Key maxKey;
    private Key minKey;

    final AtomicLong modCount;

    final AtomicLong predictedId;

    private final Random random = new Random();

//    final AbstractTABPlusTree.QueryContextHelper queryContext = new AbstractTABPlusTree.QueryContextHelper();

    private static final IllegalArgumentException APPEND_ERROR = new IllegalArgumentException("Invalid key for append");

    private static final String NAME_REGEX = "[a-zA-Z][a-zA-Z0-9_]*";

    public static void checkName(String name) throws IllegalArgumentException {
        if (!name.matches(NAME_REGEX))
            throw new IllegalArgumentException(String.format("Illegal index name \"%s\". Must match \"%s\".", name, NAME_REGEX));
    }

    /**
     * Creates a new SkipList instance
     *
     * @param config        The skipList configuration.
     * @param storageConfig The storage configuration.
     * @throws IOException On any error opening the index or creating the underlying
     *                     files.
     */
    protected AbstractFrugalSkipList(SkipListConfig<Key, Value> config, ContainerStorageConfig storageConfig) throws IOException {
        this(config, storageConfig, IndexModificationCallback.noopCallback());
    }

    /**
     * Creates a new SkipList instance
     *
     * @param config        The skipList configuration.
     * @param storageConfig The storage configuration.
     * @param callback      The callback for index modifications.
     * @throws IOException On any error opening the skipList or creating the underlying
     *                     files.
     */
    public AbstractFrugalSkipList(SkipListConfig<Key, Value> config, ContainerStorageConfig storageConfig, IndexModificationCallback<Value> callback) throws IOException {
        checkName(config.getName());

        this.config = config;
        this.storage = storageConfig.createStorage(
                config.getDirectory(),
                config.getName(),
                config.getBlockFactory(),
                config.getBlockSize(),
                config.getBufferSize(),
                x -> SkipListPage.load(config, x),
                SkipListPage::getBlock);
        this.container = this.storage.getContainer();
        this.buffer = this.storage.getBuffer();
        this.callback = callback;
        this.predictedId = new AtomicLong();

        try {
            this.loader = new SkipListLoader<>(config, container);
        } catch (IOException ioex) {
            this.container.close();
            throw ioex;
        }

        SkipListLoader.SkipListLoadResult<Key, Value> lr = loader.load();
        this.headIndex = lr.getHeadIndex();
        this.frugalPointers = lr.getFrugalPointersComputed();

        this.maxKey = lr.getMaxKey().orElse(null);
        this.minKey = lr.getMinKey().orElse(null);

        // After the fields above, because what the last clean close wrote has to win over the
        // (currently empty) result of load(); and before pageInBuffer, which consumes predictedId.
        restoreHeadIndex();

        this.pageInBuffer = new PageEntry<>(predictedId.getAndIncrement(), newPage(OptionalLong.empty(), config));
        this.modCount = new AtomicLong();

    }


     //TODO preliminary:

    private void flushOpenPage() throws IOException {
        SkipListPage<Key, Value> page = pageInBuffer.getPage();
        if (page.isEmpty())
            return;

        final long predicted = pageInBuffer.getPredictedId();
        final long actual = container.reserve();
        container.update(actual, page.getBlock());

        if (actual == predicted)
            return;

        log.info("Predicted id ({}) and actual id ({}) mismatch while flushing the open page.",
                predicted, actual);
        repairReference(page.getPrev(), actual);
        for (int i = 0; i < page.getEntryCount(); i++)
            callback.moved(page.getEntryValue(i).orElseThrow(), new TID(predicted, i), new TID(actual, i));

        for (Map.Entry<String, HeadIndexEntry<Value>> head : headIndex.entrySet()) {
            TID tid = head.getValue().getTid();
            if (tid.getBlockId() == predicted)
                head.setValue(new HeadIndexEntry<>(new TID(actual, tid.getIndex()),
                        head.getValue().getEntry(), head.getValue().getLevel()));
        }
    }



     //TODO preliminary
    private void restoreHeadIndex() throws IOException {
        SkipListLoader.StoredState<Key> state = loader.readHeadIndex();
        Map<String, SkipListLoader.StoredHead> stored = state.heads;
        predictedId.set(state.nextPredictedId);
        this.minKey = state.minKey;
        this.maxKey = state.maxKey;
        for (Map.Entry<String, SkipListLoader.StoredHead> entry : stored.entrySet()) {
            TID tid = entry.getValue().tid;
            try (Buffer.Managed<Long, SkipListPage<Key, Value>> page = buffer.get(tid.getBlockId())
                    .orElseThrow(() -> new IOException(
                            "Head of '" + entry.getKey() + "' points at missing block " + tid.getBlockId()))) {
                CacheEntry<Value> cached = page.get(p -> p.getEntry(tid.getIndex()).orElse(null));
                if (cached == null)
                    throw new IOException("Head of '" + entry.getKey()
                            + "' points at missing entry " + tid);
                headIndex.put(entry.getKey(), new HeadIndexEntry<>(tid, cached, entry.getValue().level));
            } catch (IOException | RuntimeException e) {
                // One unreadable head must not stop the others from coming back.
                log.warn("Could not restore the head of member stream '{}'.", entry.getKey(), e);
            }
        }
        if (!stored.isEmpty())
            log.info("Restored {} of {} member stream head(s) of '{}'; ids continue at {}.",
                    headIndex.size(), stored.size(), config.getName(), state.nextPredictedId);
    }

    /**
     * Method for efficiently appending values to the index. This method
     * should be overridden to support efficient appends. By default
     * it simply calls {@link #insert(String, Object)}.
     *
     * @param value The value to append.
     * @throws IllegalStateException    If this operation is invoked on a closed index.
     * @throws IOException              On any error while performing I/O operations.
     * @throws IllegalArgumentException If the value cannot be appended (i.e., the key of the element smaller than the current maximum key).
     */
    public void append(String eventStreamName, final Value value) throws IOException, IllegalArgumentException, IllegalStateException {
        ensureOpen();
        final Key key = config.getValueDescription().getKeyFunc().apply(value);

        synchronized (headIndex) {
            // First event
            if (maxKey == null) {
                appendToPage(eventStreamName, value);
                minKey = maxKey = key;
                modCount.incrementAndGet();
            }
            // Append
            else if (maxKey.compareTo(key) <= 0) {
                appendToPage(eventStreamName, value);
                maxKey = key;
                modCount.incrementAndGet();
            } else {
                //out of order
                throw APPEND_ERROR;
            }
        }
    }

    private void appendToPage(String eventStreamName, final Value value) throws IOException {

        //todo use dummy to avoid check on head for the first event

        HeadIndexEntry<Value> currentHead = headIndex.get(eventStreamName);
        TID prev = currentHead != null ? currentHead.getTid() : null;
        Ridgy ridgy = getFrugalPointer(eventStreamName, currentHead);

        Optional<Map.Entry<Integer, CacheEntry<Value>>> result = pageInBuffer.getPage().append(value, config.getValueDescription(), prev, ridgy.getTid());

        if (result.isPresent()) {
            Map.Entry<Integer, CacheEntry<Value>> entry = result.get();
            TID t = new TID(pageInBuffer.getPredictedId(), entry.getKey());
            headIndex.put(eventStreamName, new HeadIndexEntry<>(t, entry.getValue(), ridgy.getLevel()));

//            if (currentHead != null)
//                updateNext(currentHead, t);

//            System.out.println("Updated head : prev offset TID" + frugalHead.getPreviousOffset(config.getName()));
            callback.inserted(value, t);
            return;
        }
        // Did not fit
        else if (!pageInBuffer.getPage().isEmpty()) {
            pageInBuffer = rollOverPage();
            result = pageInBuffer.getPage().append(value, config.getValueDescription(), prev, ridgy.getTid());

        }

        // Notify callbacks
        if (result.isPresent()) {
            Map.Entry<Integer, CacheEntry<Value>> entry = result.get();
            TID t = new TID(pageInBuffer.getPredictedId(), entry.getKey());

            headIndex.put(eventStreamName, new HeadIndexEntry<>(t, entry.getValue(), ridgy.getLevel()));
//            if (currentHead != null)
//                updateNext(currentHead, t);

//            System.out.println("Updated head : prev offset TID" + frugalHead.getPreviousOffset(config.getName()));
            callback.inserted(value, t);
        } else {
            throw new IllegalArgumentException(
                    String.format("Given value exceeds capacity of a leaf node. Value: %s.", value));
        }
    }

    private void updateNext(HeadIndexEntry<Value> currentHead, TID next) throws IOException {

        long pageId = currentHead.getTid().getBlockId();
        if (pageId == pageInBuffer.getPredictedId()) {
            pageInBuffer.getPage().updateNextPointer(currentHead.getTid(), next);
        } else {
            try (Buffer.Managed<Long, SkipListPage<Key, Value>> prev = buffer.get(pageId).orElseThrow()) {
                prev.modify(p -> {

                    ByteBuffer b = p.getBlock().getBytes();

                    int originalOffset = b.position();
                    b.position(currentHead.getEntry().getOffset() + (2 * Long.BYTES) + (2 * Integer.BYTES));
                    b.putLong(next.getBlockId());
                    b.putInt(next.getIndex());
                    //todo : verify if repositioning and cache entry update is needed
                    b.position(originalOffset);
                    CacheEntry<Value> v = p.getEntry(currentHead.getTid().getIndex()).get();
                    v.setNext(next);

                    //update
                    return Buffer.ModResult.modified();
                });
            }

        }
    }

    private int coinToss() {
        return random.nextInt(2);
    }

    private Ridgy getFrugalPointer(String eventStreamName, HeadIndexEntry<Value> currentHead) {

        short level = 0;

        if (currentHead == null) {
//            System.out.println("First event : Setting level : " + level + " with tid null");
            return new Ridgy((short) 0, null);
        }

        Stack<Ridgy> pointersComputeStack = frugalPointers.get(eventStreamName);
        pointersComputeStack.push(new Ridgy(currentHead.getLevel(), currentHead.getTid()));

        if (coinToss() == 0) {
            //heads
            level = (short) (currentHead.getLevel() + 1);
            pointersComputeStack.pop();
//            System.out.println("Coin toss head : Setting level : " + level);
        }

        Ridgy r = pointersComputeStack.isEmpty() ? null : pointersComputeStack.peek();

        Ridgy newRidgy;

        if (r != null) {

            if (r.getLevel() == level) {
                pointersComputeStack.pop();
            }
            newRidgy = new Ridgy(level, r.getTid());

        } else {
//            System.out.println("Ridgy null : Setting level : " + level + " for prev : " + currentHead.getTid());
            newRidgy = new Ridgy(level, currentHead.getTid());
        }

        //todo optimize this
        frugalPointers.put(eventStreamName, pointersComputeStack);

//        System.out.println(" Setting ridgy : " + newRidgy.getTid() + " and level : " + newRidgy.getLevel() + " for prev : " + currentHead.getEntry().getValue());
        return newRidgy;

    }

    /**
     * Persists the page. This method handles growth of the index as well as rolling over
     * full nodes.
     *
     * @throws IOException On any I/O error writing out old flank pages.
     */
    private PageEntry<Key, Value> rollOverPage() throws IOException {
//        System.out.println("Rolling over page");
        final long id = container.reserve();
        final long nextId = predictedId.getAndIncrement();

        //todo synchronize pageentry

        SkipListPage<Key, Value> page = pageInBuffer.getPage();
        long predictedId = pageInBuffer.getPredictedId();

        page.setNext(OptionalLong.of(nextId));

        container.update(id, page.getBlock());

        if (id != predictedId) {
            log.info("Predicted id ({}) and actual id ({}) mismatch. Repairing reference in previous node.",
                    predictedId, id);
            repairReference(page.getPrev(), id);

            for (int i = 0; i < page.getEntryCount(); i++) {
                callback.moved(page.getEntryValue(i).orElseThrow(), new TID(predictedId, i), new TID(id, i));
            }
        }

        return new PageEntry<>(nextId, newPage(OptionalLong.of(id), config));
    }

    public void initialize(String eventStreamName) {
//        System.out.println("Stream name stack : "+ eventStreamName);
        this.frugalPointers.put(eventStreamName, new Stack<>());
    }

    @Override
    public void insert(String eventStreamName, Value value) throws IllegalStateException, IOException {
        append(eventStreamName, value);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Value> get(TID id) throws IOException {

        //todo
        return Optional.empty();
    }


//    /**
//     * Creates an instance of {@link AbstractQueryScope} for query processing.
//     *
//     * @param config
//     *            The index configuration.
//     * @param storage
//     *            The storage configuration.
//     * @param snapshot
//     *            The snapshot the query scope operates on.
//     * @return An instance of {@link AbstractQueryScope} for query processing.
//     */
//    protected abstract AbstractQueryScope<Key, Value> createQueryScope(TABPlusConfig<Key, Value> config,
//                                                                       ContainerStorage<TABPlusPage<Key, Value>> storage, TABPlusStateSnapshot<Key, Value> snapshot);
//


//    /**
//     * @return A snapshot of the current state of the tree. This snapshot
//     *         contains a copy of the right flank.
//     */
//    private TABPlusStateSnapshot<Key, Value> createSnapshot() {
//        List<FlankEntry<Key, Value>> flankCopy = new ArrayList<>();
//        for (FlankEntry<Key, Value> fe : rightFlank) {
//            flankCopy.add(new FlankEntry<>(fe.getPredictedId(), fe.getPage().copy(config.getBlockFactory())));
//        }
//        return new TABPlusStateSnapshot<>(getKeyRange().orElseThrow(), modCount.get(), flankCopy);
//    }


    /**
     * Fixes the next/previous neighbor linking of nodes, if an id was
     * mispredicted.
     *
     * @param pageId     The id of the page to repair the reference in.
     * @param realNextId The corrected next-id.
     * @throws IOException On any error accessing persistent storage.
     */
    private void repairReference(OptionalLong pageId, long realNextId) throws IOException {
        if (!pageId.isPresent())
            return;

        try (Buffer.Managed<Long, SkipListPage<Key, Value>> prev = buffer.get(pageId.getAsLong()).orElseThrow()) {
            prev.modify(p -> {
                p.setNext(OptionalLong.of(realNextId));
                return Buffer.ModResult.modified();
            });
        }
    }

    @Override
    public Optional<Range<Key>> getKeyRange() {
//        System.out.println("computing key range :" + minKey + ", " + maxKey);
        return maxKey != null ? Optional.of(new Range<>(minKey, maxKey, true, true)) : Optional.empty();
    }

    @Override
    public Optional<Range<Key>> getKeyRangeForEventStream(String eventStreamName) {
        return Optional.empty();
    }

    @Override
    public Cursor<Value> filter(String eventStreamName, Range<Key> keyRange, Predicate<Value> predicate) throws IllegalStateException, IOException {

        ensureOpen();
        return new AbstractCursor<>() {

            private CacheEntry<Value> current;
            private PageEntry<Key, Value> currentListPage = pageInBuffer;
            //            private SkipListPage<Key, Value> currentListPage = pageInBuffer.getPage();
            private CacheEntry<Value> last;
            boolean checkPrev = false;

            private void computeFirst() throws IOException {
                while (current != null) {

                    Value value = current.getValue();
                    final Key key = config.getValueDescription().getKeyFunc().apply(value);
                    //todo recheck this condition : high is greater than or equal to the current value
                    if (keyRange.getUpper().compareTo(key) == 0) {
                        last = current;
//                        System.out.println("Computed first key : " + last.getValue());
                        break;
                    } else if (keyRange.getUpper().compareTo(key) > 0) {

                        if (!checkPrev) {
                            last = current;
//                        System.out.println("Computed first key : " + last.getValue());
                            break;
                        }

                    } else if (keyRange.getLower().compareTo(key) > 0) {
                        break;
                    }

                    TID frugalPrev = current.getFrugalPrev() != null && !checkPrev ? current.getFrugalPrev() : current.getPrev();

//                    System.out.println("Current value : " + current.getValue());
//                    System.out.println("Received frugal prev : " + frugalPrev);

                    if (frugalPrev != null && frugalPrev.getBlockId() != -1) {

                        if (frugalPrev.getBlockId() == pageInBuffer.getPredictedId())
                            currentListPage = pageInBuffer;
                        else if (frugalPrev.getBlockId() != currentListPage.getPredictedId()) { // && frugalPrev.getBlockId() != 0

                            //todo fix this for current list page
                            try (Buffer.ReadOnly<Long, SkipListPage<Key, Value>> page =
                                         storage.getBuffer().getReadOnlyInstance(frugalPrev.getBlockId())
                                                 .orElseThrow(() -> new IOException("Container ID Corrupted"))) {

                                currentListPage = new PageEntry<>(page.getKey(), page.getValue());

                            } catch (Exception e) {
                                System.out.println(e.getMessage());
                                throw new RuntimeException(e);
                            }

                        }
                        //todo verify else case

                        Optional<CacheEntry<Value>> c = currentListPage.getPage().getEntry(frugalPrev.getIndex());

                        CacheEntry<Value> cacheEntry = c.get();
                        Value v = cacheEntry.getValue();
                        final Key k = config.getValueDescription().getKeyFunc().apply(v);

                        if (keyRange.getUpper().compareTo(k) > 0 && !checkPrev)
                            checkPrev = true;
                        else {
                            current = cacheEntry;
                            checkPrev = false;
                        }

                    } else {
                        //todo  else
                        last = current;
//                        System.out.println("Computed first key finally : " + last.getValue());
                        break;
                    }

                }
            }

            @Override
            protected Optional<? extends Value> computeNext() throws IOException {
//                System.out.println("Executing computeNext()");

                while (last != null) {

                    var v = last.getValue();
                    Key k = config.getValueDescription().getKeyFunc().apply(v);

                    if (!keyRange.contains(k))
                        break;

                    TID prev = last.getPrev();

                    if (prev != null && prev.getBlockId() != -1) {

                        if (prev.getBlockId() == pageInBuffer.getPredictedId()) {
                            currentListPage = pageInBuffer;
                        } else if (prev.getBlockId() != currentListPage.getPredictedId()) {
//                            System.out.println("Fetching prev block : " + prev.getBlockId());

                            try (Buffer.ReadOnly<Long, SkipListPage<Key, Value>> page =
                                         storage.getBuffer().getReadOnlyInstance(prev.getBlockId()).orElseThrow(()
                                                 -> new IOException("Container ID Corrupted"))) {
//                                System.out.println("Fetched prev block : " + page.getKey());
                                currentListPage = new PageEntry<>(page.getKey(), page.getValue());
                            } catch (Exception e) {
                                System.out.println(e.getMessage());
                                throw new RuntimeException(e);
                            }

                        }
                        //todo verify else case
                        last = currentListPage.getPage().getEntry(prev.getIndex()).get();
//                        System.out.println("Computed prev value : " + last.getValue() + " with prev  " + last.getPrev());

                    } else
                        last = null;


                    if (predicate.test(v)) {
                        return Optional.of(v);
                    }
                }

                return Optional.empty();
            }

            @Override
            protected Optional<? extends Value> doOpen() throws IOException {
                //read head
                HeadIndexEntry<Value> head = headIndex.get(eventStreamName);

                if (head == null)
                    return Optional.empty();

                current = head.getEntry();
                computeFirst();
                return computeNext();
            }

            @Override
            protected void doClose() throws IOException {
                super.close();
            }
        };
    }


    /*
    public Cursor<Value> filterForward(String eventStreamName, Range<Key> keyRange, Predicate<Value> predicate) throws IllegalStateException, IOException {

        ensureOpen();
        return new AbstractCursor<>() {

            private CacheEntry<Value> current;
            private PageEntry<Key, Value> currentListPage = pageInBuffer;
            //            private SkipListPage<Key, Value> currentListPage = pageInBuffer.getPage();
            private CacheEntry<Value> first;

            private void computeFirst() throws IOException {
                while (current != null) {

                    Value value = current.getValue();
                    final Key key = config.getValueDescription().getKeyFunc().apply(value);
                    if (keyRange.getLower().equals(key)) { //todo recheck this condition
                        first = current;
//                        System.out.println("Computed first key : " + first.getValue());
                        break;
                    } else if (keyRange.getLower().compareTo(key) > 0) {
                        break;
                    }

                    TID frugalPrev = current.getFrugalPrev() != null ? current.getFrugalPrev() : current.getPrev();

//                    System.out.println("Current value : " + current.getValue());
//                    System.out.println("Received frugal prev : " + frugalPrev);

                    if (frugalPrev != null && frugalPrev.getBlockId() != -1) {

                        if (frugalPrev.getBlockId() != currentListPage.getPredictedId()) { // && frugalPrev.getBlockId() != 0

                            //todo fix this for current list page
                            try (Buffer.ReadOnly<Long, SkipListPage<Key, Value>> page =
                                         storage.getBuffer().getReadOnlyInstance(frugalPrev.getBlockId())
                                                 .orElseThrow(() -> new IOException("Container ID Corrupted"))) {

                                currentListPage = new PageEntry<>(page.getKey(), page.getValue());

                            } catch (Exception e) {
                                System.out.println(e.getMessage());
                                throw new RuntimeException(e);
                            }

                        }
                        //todo verify else case

                        Optional<CacheEntry<Value>> c = currentListPage.getPage().getEntry(frugalPrev.getIndex());
                        current = c.get();

                    } else {
                        //todo  else
                        first = current;
//                        System.out.println("Computed first key finally : " + first.getValue());
                        break;
                    }

                }
            }

            @Override
            protected Optional<? extends Value> computeNext() throws IOException {
//                System.out.println("Executing computeNext()");

                while (first != null) {

                    var v = first.getValue();
                    Key k = config.getValueDescription().getKeyFunc().apply(v);

                    if (!keyRange.contains(k))
                        break;

                    TID next = first.getNext();

                    if (next != null && next.getBlockId() != -1) {

                        if (next.getBlockId() == pageInBuffer.getPredictedId()) {
                            currentListPage = pageInBuffer;
                        } else if (next.getBlockId() != currentListPage.getPredictedId()) {
//                            System.out.println("Fetching next block : " + next.getBlockId());

                            try (Buffer.ReadOnly<Long, SkipListPage<Key, Value>> page =
                                         storage.getBuffer().getReadOnlyInstance(next.getBlockId()).orElseThrow(()
                                                 -> new IOException("Container ID Corrupted"))) {
//                                System.out.println("Fetched next block : " + page.getKey());
                                currentListPage = new PageEntry<>(page.getKey(), page.getValue());
                            } catch (Exception e) {
                                System.out.println(e.getMessage());
                                throw new RuntimeException(e);
                            }

                        }
                        //todo verify else case
                        first = currentListPage.getPage().getEntry(next.getIndex()).get();
//                        System.out.println("Computed next value : " + first.getValue() + " with next  " + first.getNext());

                    } else
                        first = null;


                    if (predicate.test(v)) {
                        return Optional.of(v);
                    }
                }

                return Optional.empty();
            }

            @Override
            protected Optional<? extends Value> doOpen() throws IOException {
                System.out.println("Executing doOpen");
                //read head
                HeadIndexEntry<Value> head = headIndex.get(eventStreamName);

                if (head == null)
                    return Optional.empty();

                current = head.getEntry();
                computeFirst();
                return computeNext();
            }

            @Override
            protected void doClose() throws IOException {
                System.out.println("Executing doClose");
                super.close();
            }
        };
    }
    */

    @Override
    public void close() throws IOException {
        synchronized (closeLock) {
            if (closed)
                return;
            closed = true;

            // The page currently being filled has never reached the container: rollOverPage is
            // the only path that writes one, and it only runs when a page fills up. Without
            // this, a list that never filled a page loses everything it was given.
            flushOpenPage();

            // Written here and nowhere else, so the cost is one block per list lifetime.
            // Must happen before the container closes, and after flushOpenPage(), which may
            // repoint head TIDs. The predicted id goes with them so the next open continues the
            // same id sequence instead of colliding with the blocks just written.
            loader.writeHeadIndex(headIndex, predictedId.get(), minKey, maxKey);

            buffer.close();
            container.close();
            loader.close();
        }
    }

    @Override
    public boolean isOpen() {
        return false;
    }

    /**
     * Ensures that the container is open.
     *
     * @throws IllegalStateException If this container is closed already.
     */
    void ensureOpen() {
        if (closed)
            throw new IllegalStateException("Operation not permitted on closed Container.");
    }

    @Override
    public Cursor<Value> scan(String eventStreamName) throws IllegalStateException, IOException {
        return this.filter(eventStreamName, x -> true);
    }

    @Override
    public Cursor<Value> filter(String eventStreamName, Predicate<Value> predicate) throws IllegalStateException, IOException {
        Optional<Range<Key>> keyRange = getKeyRange();
        if (keyRange.isPresent())
            return filter(eventStreamName, keyRange.get(), predicate);
        else {
            return Cursor.emptyCursor();
        }
    }

}


//    @Override
//    public Cursor<Value> get(Key key) throws IllegalStateException, IOException {
//        return OrderedIndex.super.get(key);
//    }
//
//
//


//    @Override
//    public Optional<Value> getFirst(Key key) throws IllegalStateException, IOException {
//        return OrderedIndex.super.getFirst(key);
//    }

//    @Override
//    public Cursor<Value> scan(Range<Key> range) throws IllegalStateException, IOException {
//        return OrderedIndex.super.scan(range);
//    }
//