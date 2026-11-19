package de.umr.chronicledb.event.store.skiplist.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.ClusteredEventStore;
import de.umr.chronicledb.event.store.EventStore;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.event.SystemTimeWrapper;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.ClusteredIndex;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.OrderedIndex;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.skiplist.FrugalSkipList;
import de.umr.event.Event;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import lombok.Getter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

public abstract class AbstractFrugalListEventStore implements ClusteredIndex<Long, Event>, ClusteredEventStore {

    /**
     * Factory for the primary index
     *
     * @param <T>
     */
    public interface SkipListFactory<T extends AbstractFrugalSkipList<SystemTimeKey, SystemTimeEvent>> {
        T create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException;

        SkipListConfig<SystemTimeKey, SystemTimeEvent> getConfig();

        ContainerStorageConfig getStorageConfig();
    }

    private static final Logger log = LogManager.getLogger();

    private final Object closeLock = new Object();

    private volatile boolean closed = false;

    /**
     * The name of the stream
     */
    @Getter
    final String streamName;

    /**
     * The event schema
     */
    @Getter
    private final EventSchema schema;

    /**
     * The underlying {@link FrugalSkipList} instance.
     */
    final AbstractFrugalSkipList<SystemTimeKey, SystemTimeEvent> primaryIndex;

    /**
     * The secondary indexes
     */
    final Map<Attribute, ? extends SecondaryIndex<?>> secondaryIndexes;

    /**
     * The object providing sequence to assign global transaction_id
     */
    public static SystemTimeSequenceProvider systemTimeSequenceProvider;


    /**
     * Creates a new AbstractFrugalListEventStore.
     *
     * @param streamName The name of the stream.
     * @param factory    The factory for creating the primary index ({@link AbstractFrugalSkipList}).
     * @param schema     The event schema.
     */
    protected AbstractFrugalListEventStore(String streamName,
                                           SkipListFactory<? extends AbstractFrugalSkipList<SystemTimeKey, SystemTimeEvent>> factory,
                                           Map<Attribute, ? extends SecondaryIndex<?>> secondaryIndexes,
                                           EventSchema schema, SystemTimeSequenceProvider systemTimeSequenceProvider) throws IOException {
        this.streamName = streamName;
        this.primaryIndex = factory.create(createCallback(schema, secondaryIndexes));
        this.secondaryIndexes = secondaryIndexes;
        this.schema = schema;

        if (AbstractTABPlusEventStore.systemTimeSequenceProvider == null) {
            AbstractTABPlusEventStore.systemTimeSequenceProvider = systemTimeSequenceProvider;
        }

    }


    @Override
    public Optional<Range<Long>> getKeyRange() {
        return primaryIndex.getKeyRange()
                .map(SystemTimeKey::mapKeyRange);
    }

    @Override
    public Optional<Range<Long>> getKeyRangeForEventStream(String eventStreamName) {
        return primaryIndex.getKeyRange()
                .map(SystemTimeKey::mapKeyRange);
    }

    @Override
    public boolean isOpen() {
        return !closed;
    }

    @Override
    public void close() throws IOException {
        synchronized (closeLock) {
            if (closed)
                return;
            closed = true;

            primaryIndex.close();
            for (var si : secondaryIndexes.values()) {
                si.close();
            }

        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(String eventStreamName, final Event value) throws IOException {
        var ste = new SystemTimeWrapper(value, systemTimeSequenceProvider.getNextSystemTimeSequence());
        try {
            primaryIndex.append(eventStreamName, ste);
        } catch (IllegalArgumentException iea) {
        }
    }

    //    @Override
    public void insert(String eventStreamName, final SystemTimeWrapper value) throws IOException {
        try {
            primaryIndex.append(eventStreamName, value);
        } catch (IllegalArgumentException iea) {

        }
    }

    /**
     * Re-applies an event recovered from the write-ahead log to the given event
     * stream, preserving its original system time. Out-of-order events are
     * dropped, matching {@link #insert(String, SystemTimeWrapper)}.
     *
     * @param eventStreamName The clustered event-stream name.
     * @param event           The recovered event (its system time is preserved).
     */
    public void recoverInsert(String eventStreamName, final SystemTimeEvent event) throws IOException {
        try {
            primaryIndex.append(eventStreamName, event);
        } catch (IllegalArgumentException iea) {
            // Out of key order relative to what is already present -> drop.
        }
    }

    /**
     * @return The highest system time durably present across all event streams
     *         in this (shared) store, or {@code -1} if empty. Used by WAL
     *         recovery to skip clustered events that are already persisted.
     */
    public long getMaxSystemTime() {
        return getKeyRange().map(Range::getUpper).orElse(-1L);
    }


    public void initialize(String eventStreamName) {
        this.primaryIndex.initialize(eventStreamName);
    }

    /* ***************************************************************************
     *
     * 1:1 method delegation
     *
     * *************************************************************************** */

    @Override
    public Cursor<Event> filter(String eventStreamName, Range<Long> keyRange, Predicate<Event> predicate) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.filter(eventStreamName, SystemTimeKey.mapKeyRangeReverse(keyRange), mapPredicate(predicate));
        return mergeResults(primary);
    }

    @Override
    public Cursor<Event> filter(String eventStreamName, Predicate<Event> predicate) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.filter(eventStreamName, mapPredicate(predicate));
        return mergeResults(primary);
    }

    @Override
    public Cursor<Event> scan(String eventStreamName, Range<Long> range) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.scan(eventStreamName, SystemTimeKey.mapKeyRangeReverse(range));
        return mergeResults(primary);
    }

    @Override
    public Cursor<Event> scan(String eventStreamName) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.scan(eventStreamName);
        return mergeResults(primary);
    }


    /* *****************************************************************************
     *
     * Utility
     *
     * *****************************************************************************/

    private static IndexModificationCallback<SystemTimeEvent> createCallback(EventSchema schema, Map<Attribute, ? extends SecondaryIndex<?>> indexes) {
        if (indexes.isEmpty())
            return IndexModificationCallback.noopCallback();

        final SecondaryIndex<?>[] idxs = new SecondaryIndex[indexes.size()];
        final int[] aIdx = new int[idxs.length];

        int i = 0;
        for (var kv : indexes.entrySet()) {
            idxs[i] = kv.getValue();
            aIdx[i++] = schema.getAttributeIndex(kv.getKey().getName());
        }

        class UpdatePred<T extends Comparable<T>> implements Predicate<SecondaryIndexEntry<T>> {
            final TID src;

            public UpdatePred(TID src) {
                this.src = src;
            }

            @Override
            public boolean test(SecondaryIndexEntry secondaryIndexEntry) {
                return src.equals(secondaryIndexEntry.getTid());
            }
        }

        return new IndexModificationCallback<>() {

            private final Logger log = LogManager.getLogger();

            @Override
            public void inserted(SystemTimeEvent event, TID id) {
                for (int i = 0; i < idxs.length; i++) {
                    var value = event.get(aIdx[i], Comparable.class);
                    var sie = new SecondaryIndexEntry(value, event.getT1(), event.getSystemTime(), id);
                    try {
                        idxs[i].insert(sie);
                    }
                    // TODO: How to handle this?
                    catch (IOException ioException) {
                        log.error("Could not update secondary index.", ioException);
                    }
                }
            }

            @Override
            public void moved(SystemTimeEvent event, TID idOld, TID idNew) {
                for (int i = 0; i < idxs.length; i++) {
                    var value = event.get(aIdx[i], Comparable.class);
                    var sie = new SecondaryIndexEntry(value, event.getT1(), event.getSystemTime(), idNew);
                    try {
                        idxs[i].updateEntry(sie, new UpdatePred<>(idOld));
                    }
                    // TODO: How to handle this?
                    catch (IOException ioException) {
                        log.error("Could not update secondary index.", ioException);
                    }
                }
            }
        };
    }

    private static Predicate<SystemTimeEvent> mapPredicate(Predicate<Event> in) {
        return in::test;
    }

    private static Cursor<Event> mergeResults(Cursor<? extends Event> regular) throws IOException {
        return (Cursor<Event>) regular;
    }


}