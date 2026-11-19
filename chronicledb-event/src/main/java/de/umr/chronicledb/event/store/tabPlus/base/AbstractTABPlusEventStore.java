package de.umr.chronicledb.event.store.tabPlus.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.AggregatedEventStore;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.event.SystemTimeWrapper;
import de.umr.chronicledb.event.wal.Wal;
import de.umr.chronicledb.event.wal.WriteAheadLog;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationOptimizer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.MutableEventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimizer;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.event.Event;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import de.umr.event.schema.SchemaException;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The AbstractTABPlusEventStore is a event store backed by a
 * {@link TABPlusTree}. It supports secondary indexes on event attributes
 * and insertion of out-of-order events.
 */
public abstract class AbstractTABPlusEventStore implements AggregatedEventStore {

    /**
     * Factory for the primary index
     * @param <T>
     */
    public interface TABFactory<T extends AbstractTABPlusTree<SystemTimeKey, SystemTimeEvent>> {
        T create( IndexModificationCallback<SystemTimeEvent> callback ) throws IOException;
        TABPlusConfig<SystemTimeKey,SystemTimeEvent> getConfig();
        ContainerStorageConfig getStorageConfig();
    }


    private static final Logger log = LogManager.getLogger();

    private final Object closeLock = new Object();

    private volatile boolean closed = false;

    /** The name of the stream */
    final String streamName;

    /**
     * The underlying {@link TABPlusTree} instance.
     */
    final AbstractTABPlusTree<SystemTimeKey,SystemTimeEvent> primaryIndex;

    /**
     * The secondary indexes
     */
    final Map<Attribute, ? extends SecondaryIndex<?>> secondaryIndexes;

    /**
     * The out-of-order store
     */
    final OutOfOrderStore<SystemTimeKey, SystemTimeEvent> oooStore;

    private final TABPlusEventStoreComponents components;

    /**
     * The optimizer for event processing queries
     */
    private final EPAOptimizer epaOptimizer;

    /**
     * Optimizes aggregates
     */
    private final EventAggregationOptimizer optimizer;

    /**
     * The aggreagte compiler used to translate aggregate specifications into
     * executable aggregate functions
     */
    private final EventAggregateCompiler compiler;

    /**
     * The object providing sequence to assign global transaction_id
     */
    public static SystemTimeSequenceProvider systemTimeSequenceProvider;

    /**
     * Optional write-ahead log. When attached (see {@link #attachWal(Wal)}),
     * every inserted event is durably appended to the log <em>before</em> it is
     * applied to the primary index, so events that were accepted but not yet
     * persisted can be recovered after a crash. {@code null} means no WAL.
     */
    protected Wal<Long, SystemTimeEvent> wal;

    /**
     * The WAL series id of this store's stream, taken from its configuration.
     * It is part of the stream's identity (assigned when the stream is created)
     * and is used by the engine to tag and route this stream's WAL records.
     * {@code -1} means unassigned. Set by the loader after construction.
     */
    private long seriesId = -1;

    /** @return this stream's WAL series id, or {@code -1} if unassigned. */
    public long getSeriesId() {
        return seriesId;
    }

    /** Sets this stream's WAL series id (called by the loader from the config). */
    public void setSeriesId(long seriesId) {
        this.seriesId = seriesId;
    }

    /**
     * Creates a new AbstractTABPlusEventStore.
     *
     * @param streamName      The name of the stream.
     * @param tabFactory      The factory for creating the primary index ({@link AbstractTABPlusTree}).
     * @param oooStore        The underlying {@link OutOfOrderStore}.
     * @param schema          The event schema.
     * @param aggregateConfig The configured materialized aggregates.
     */
    protected AbstractTABPlusEventStore(String streamName,
                                        TABFactory<? extends AbstractTABPlusTree<SystemTimeKey,SystemTimeEvent>> tabFactory,
                                        Map<Attribute,? extends SecondaryIndex<?>> secondaryIndexes,
                                        OutOfOrderStore<SystemTimeKey, SystemTimeEvent> oooStore,
                                        EventSchema schema,
                                        EventAggregationConfig aggregateConfig, SystemTimeSequenceProvider systemTimeSequenceProvider) throws IOException {
        this.streamName = streamName;
        this.primaryIndex = tabFactory.create(createCallback(schema,secondaryIndexes));
        this.secondaryIndexes = secondaryIndexes;
        this.oooStore = oooStore;
        this.compiler = new EventAggregateCompiler(schema);
        this.optimizer = new EventAggregationOptimizer(schema, aggregateConfig.getAggregates());
        this.components = new TABPlusEventStoreComponents() {

            @Override
            public boolean matchesSource(Stream stream) {
                return streamName.equalsIgnoreCase(stream.getName());
            }

            @Override
            public EventSchema getSchema() {
                return schema;
            }

            @Override
            public AggregatedEventStore getStore() {
                return AbstractTABPlusEventStore.this;
            }

            @Override
            public AbstractTABPlusTree<SystemTimeKey, SystemTimeEvent> getPrimaryIndex() {
                return primaryIndex;
            }

            @Override
            public OutOfOrderStore<SystemTimeKey, SystemTimeEvent> getOutOfOrderStore() {
                return oooStore;
            }

            @Override
            public EventAggregateCompiler getAggregateCompiler() {
                return compiler;
            }

            @Override
            public EventAggregationOptimizer getAggregationOptimizer() {
                return optimizer;
            }

            @Override
            public TABPlusConfig<SystemTimeKey,SystemTimeEvent> getPrimaryIndexConfig() {
                return tabFactory.getConfig();
            }

            @Override
            public ContainerStorageConfig getPrimaryIndexStorageConfig() {
                return tabFactory.getStorageConfig();
            }

            @Override
            public <K extends Comparable<K>> Optional<SecondaryIndex<K>> getSecondaryIndex(String attribtue, Class<K> clazz) {
                Attribute a = schema.byName(attribtue);
                if ( !clazz.isAssignableFrom(a.getType().getJavaType()) )
                    throw new SchemaException("Type of attribute \"" + a.getName() + "\" is " + a.getType() + ", but request an index for " + clazz.getSimpleName());
                return Optional.ofNullable( (SecondaryIndex<K>) secondaryIndexes.get( schema.byName(attribtue) ) );
            }
        };
        this.epaOptimizer = new EPAOptimizer(components);

        if (AbstractTABPlusEventStore.systemTimeSequenceProvider == null) {
            AbstractTABPlusEventStore.systemTimeSequenceProvider = systemTimeSequenceProvider;
        }

    }

    private List<Aggregate<SystemTimeEvent, ?, ?>> optimizeAndCompile(List<? extends EventAggregate> aggregates) {
        Set<EventAggregate> optimized = optimizer.optimize(new HashSet<>(aggregates));
        return optimized.stream()
                .map(x -> compiler.compile(x).getAggregateFunction())
                .sorted(Comparator.comparing(Aggregate::getId))
                .collect(Collectors.toList());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getStreamName() {
        return streamName;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EventSchema getSchema() {
        return compiler.getSchema();
    }

    @Override
    public Optional<Range<Long>> getKeyRange() {
        return primaryIndex.getKeyRange()
                .map(SystemTimeKey::mapKeyRange)
                .map(pr ->
                    oooStore.getKeyRange()
                        .map(SystemTimeKey::mapKeyRange)
                        .map(pr::union).orElse(pr)
        );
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
            if (oooStore.mergeOnClose())
                mergeOutOfOrder();

            oooStore.close();
            primaryIndex.close();
            for ( var si : secondaryIndexes.values() ) {
                si.close();
            }

            // Everything the store accepted is now durable in the primary index
            // and out-of-order store, so the WAL is no longer needed and can be
            // discarded. Doing this last keeps the log valid if any close above
            // fails or the process crashes mid-shutdown.
            if (wal != null) {
                wal.discard();
                wal.close();
            }
        }
    }

    TABPlusEventStoreComponents getComponents() {
        return components;
    }

    /* *****************************************************************************
     *
     * INSERTION
     *
     * *****************************************************************************/


    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(final Event value) throws IOException {
        var ste = new SystemTimeWrapper(value, systemTimeSequenceProvider.getNextSystemTimeSequence());
        if (wal != null)
            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, ste);
        try {
            primaryIndex.append(ste);
        } catch (IllegalArgumentException iea) {
            addOutOfOrder(ste);
        }
    }

    @Override
    public void insert(final SystemTimeWrapper value) throws IOException{
        if (wal != null)
            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, value);
        try {
            primaryIndex.append(value);
        } catch (IllegalArgumentException iea) {
            addOutOfOrder(value);
        }
    }

    protected void addOutOfOrder(final SystemTimeWrapper value) throws IOException {
        try {
            this.oooStore.insert(value);
        } catch (BufferOverflowException boe) {
            log.info("Out-of-order capacity exceeded. Merging.");
            mergeOutOfOrder();
            this.oooStore.insert(value);
        }
    }

    private void mergeOutOfOrder() throws IOException {
        try (var mc = oooStore.merge()) {
            primaryIndex.insert(mc.iterate(), oooStore.isMergeCursorOrdered());
            mc.closeSuccess();
        }
    }

    /* *****************************************************************************
     *
     * WRITE-AHEAD LOG
     *
     * *****************************************************************************/

    /**
     * Attaches a write-ahead log to this store. Once attached, every subsequent
     * insert is durably logged before being applied. Typically called by the
     * loader after recovery has replayed any pre-crash records.
     *
     * @param wal The write-ahead log (may be {@code null} to detach).
     */
    public void attachWal(Wal<Long, SystemTimeEvent> wal) {
        this.wal = wal;
    }

    /**
     * @return The highest system time durably present in this store (across the
     *         primary index and the out-of-order store), or {@code -1} if the
     *         store is empty. Used by recovery to skip WAL records that are
     *         already persisted.
     */
    public long getMaxSystemTime() {
        long max = -1;
        var primary = primaryIndex.getKeyRange();
        if (primary.isPresent())
            max = Math.max(max, primary.get().getUpper().getSystemTime());
        var ooo = oooStore.getKeyRange();
        if (ooo.isPresent())
            max = Math.max(max, ooo.get().getUpper().getSystemTime());
        return max;
    }

    /**
     * Re-applies an event recovered from the WAL, preserving its original system
     * time. In-order events go to the primary index; events that arrive out of
     * key order (relative to what is already present) go to the out-of-order
     * store, reproducing the store's pre-crash state.
     *
     * @param event The recovered event.
     * @throws IOException On any I/O error.
     */
    public void recoverInsert(SystemTimeEvent event) throws IOException {
        try {
            primaryIndex.append(event);
        } catch (IllegalArgumentException outOfOrder) {
            try {
                oooStore.insert(event);
            } catch (BufferOverflowException boe) {
                mergeOutOfOrder();
                oooStore.insert(event);
            }
        }
    }

    /**
     * Forces everything logged so far to durable storage. After this returns,
     * all inserts up to this point survive a crash and will be recovered on the
     * next load. No-op if no WAL is attached.
     *
     * @throws IOException On any I/O error.
     */
    public void checkpointWal() throws IOException {
        if (wal != null)
            wal.checkpoint();
    }

    /* *****************************************************************************
	 *
	 * Aggregate related stuff --> Requires mapping
	 *
	 * *****************************************************************************/

    /**
     * {@inheritDoc}
     */
    @Override
    public EventAggregationValues getAggregates(List<? extends EventAggregate> aggregates)
            throws IllegalStateException, IOException {

    	var compiled = optimizeAndCompile(aggregates);
		var primary = this.primaryIndex.getAggregates(compiled);
		var ooo = this.oooStore.getAggregates(compiled);

        return new EventAggregationValues(
                optimizer,
                compiler,
                primary.merge(ooo));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EventAggregationValues getAggregates(Range<Long> keyRange, List<? extends EventAggregate> aggregates)
            throws IllegalStateException, IOException {

		var compiled = optimizeAndCompile(aggregates);
		var primary = this.primaryIndex.getAggregates(SystemTimeKey.mapKeyRangeReverse(keyRange),compiled);
		var ooo = this.oooStore.getAggregates(SystemTimeKey.mapKeyRangeReverse(keyRange),compiled);

        return new EventAggregationValues(
                optimizer,
                compiler,
				primary.merge(ooo));
    }

    /**
     * {@inheritDoc}
     */
    public Cursor<Event> filter(Predicate<Event> predicate,
                                Predicate<EventAggregationValues> treePredicate) throws IOException {

        final MutableEventAggregationValues meav = new MutableEventAggregationValues(optimizer, compiler);
        Predicate<AggregationValues<SystemTimeEvent>> mappedPredicate = av -> {
            meav.setWrapped(av);
            return treePredicate.test(meav);
        };

		var primary = this.primaryIndex.filter(mapPredicate(predicate),mappedPredicate);
		var ooo = this.oooStore.filter(mapPredicate(predicate),mappedPredicate);
		return mergeResults(primary,ooo);
    }

    /**
     * {@inheritDoc}
     */
    public Cursor<Event> filter(Range<Long> keyRange, Predicate<Event> predicate,
                                Predicate<EventAggregationValues> treePredicate) throws IOException {
        final MutableEventAggregationValues meav = new MutableEventAggregationValues(optimizer, compiler);
        Predicate<AggregationValues<SystemTimeEvent>> mappedPredicate = av -> {
            meav.setWrapped(av);
            return treePredicate.test(meav);
        };

		var primary = this.primaryIndex.filter(SystemTimeKey.mapKeyRangeReverse(keyRange), mapPredicate(predicate),mappedPredicate);
		var ooo = this.oooStore.filter(SystemTimeKey.mapKeyRangeReverse(keyRange), mapPredicate(predicate),mappedPredicate);
		return mergeResults(primary,ooo);

    }

    /* ***************************************************************************
     *
     * 1:1 method delegation
     *
     * *************************************************************************** */

    @Override
    public Cursor<Event> filter(Range<Long> keyRange, Predicate<Event> predicate) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.filter(SystemTimeKey.mapKeyRangeReverse(keyRange), mapPredicate(predicate));
        var ooo = this.oooStore.filter(SystemTimeKey.mapKeyRangeReverse(keyRange), mapPredicate(predicate));
        return mergeResults(primary,ooo);
    }

    @Override
    public Cursor<Event> filter(Predicate<Event> predicate) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.filter(mapPredicate(predicate));
        var ooo = this.oooStore.filter(mapPredicate(predicate));
        return mergeResults(primary,ooo);
    }

    @Override
    public Cursor<Event> scan(Range<Long> range) throws IllegalStateException, IOException {
        var primary = this.primaryIndex.scan(SystemTimeKey.mapKeyRangeReverse(range));
        var ooo = this.oooStore.scan(SystemTimeKey.mapKeyRangeReverse(range));
        return mergeResults(primary,ooo);
    }

    @Override
    public Cursor<Event> scan() throws IllegalStateException, IOException {
        var primary = this.primaryIndex.scan();
        var ooo = this.oooStore.scan();
        return mergeResults(primary,ooo);
    }

    /* *****************************************************************************
     *
     * EPA Stuff
     *
     * *****************************************************************************/

    @Override
    public EPA optimizeEPA(EPA query, Range<Long> timeInterval) throws IOException {
        return epaOptimizer.optimize(query, timeInterval);
    }

    /* *****************************************************************************
	 *
	 * Utility
	 *
	 * *****************************************************************************/

    private static IndexModificationCallback<SystemTimeEvent> createCallback( EventSchema schema, Map<Attribute,? extends SecondaryIndex<?>> indexes) {
        if ( indexes.isEmpty() )
            return IndexModificationCallback.noopCallback();

        final SecondaryIndex<?>[] idxs = new SecondaryIndex[indexes.size()];
        final int[] aIdx = new int[idxs.length];

        int i = 0;
        for ( var kv : indexes.entrySet() )  {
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
                for ( int i = 0; i < idxs.length; i++ ) {
                    var value = event.get(aIdx[i], Comparable.class);
                    var sie = new SecondaryIndexEntry(value, event.getT1(), event.getSystemTime(), id );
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
                for ( int i = 0; i < idxs.length; i++ ) {
                    var value = event.get(aIdx[i], Comparable.class);
                    var sie = new SecondaryIndexEntry(value, event.getT1(), event.getSystemTime(), idNew );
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

    private static Predicate<SystemTimeEvent> mapPredicate( Predicate<Event> in ) {
        return in::test;
    }

	private static Cursor<Event> mergeResults( Cursor<? extends Event> regular, Cursor<? extends Event> oooResult ) throws IOException {
		if (oooResult.open().hasNext()) {
			return new BinaryMerger(regular, oooResult);
		} else {
			oooResult.close();
			return (Cursor<Event>) regular;
		}
	}


	/**
	 * Merges query results from the tree and the out-of-order store in
	 * ascending key-order.
	 */
	private static class BinaryMerger extends AbstractCursor<Event> {

		private final Cursor<? extends Event>	regularCursor;

		private final Cursor<? extends Event>	oooCursor;

		private final Event[]		recent	= new Event[2];

		/**
		 * Creates a new BinaryMerger instance
		 *
		 * @param regularCursor
		 *            The regular cursor.
		 * @param oooCursor
		 *            The out-of-order cursor.
		 */
		public BinaryMerger(Cursor<? extends Event> regularCursor, Cursor<? extends Event> oooCursor) {
			this.regularCursor = regularCursor;
			this.oooCursor = oooCursor;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		protected Optional<Event> computeNext() {

			Event result = null;

			if ( recent[0] != null ) {

				if ( recent[1] == null ) {
					result = recent[0];
					recent[0] = regularCursor.hasNext() ? regularCursor.next() : null;
				}
				else {
					if (recent[0].getT1() <= recent[1].getT1()) {
						result = recent[0];
						recent[0] = regularCursor.hasNext() ? regularCursor.next() : null;
					}
					else {
						result = recent[1];
						recent[1] = oooCursor.hasNext() ? oooCursor.next() : null;
					}
				}
			}
			else if ( recent[1] != null ) {
				result = recent[1];
				recent[1] = oooCursor.hasNext() ? oooCursor.next() : null;
			}
			return Optional.ofNullable(result);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		protected Optional<Event> doOpen() throws IOException {
			if ( !regularCursor.isOpen() )
				regularCursor.open();

			if ( !oooCursor.isOpen() )
				oooCursor.open();

			if ( regularCursor.hasNext() ) {
				recent[0] = regularCursor.next();
			}
			if ( oooCursor.hasNext() ) {
				recent[1] = oooCursor.next();
			}
			return computeNext();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		protected void doClose() throws IOException {
			regularCursor.close();
			oooCursor.close();
		}
	}
}
