package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.FilterCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Base implementation of an {@link OutOfOrderStore} without index. That is, a scan is required to
 * access a specific key or key range. In contrast to {@link AbstractIndexedOutOfOrderQueue indexed queues},
 * non-indexed variants exhibit no recovery time and allow for slightly faster appends.
 * @param <Key> The key type.
 * @param <Value> The value type.
 */
public abstract class AbstractDirectOutOfOrderQueue<Key extends Comparable<Key>, Value> implements OutOfOrderStore<Key,Value> {

    private static final Logger log = LogManager.getLogger();

    /** The key extractor */
    private final Function<Value, Key> keyFunc;

    /** The backing store */
    private final OutOfOrderBackend<Value> store;

    private Key minKey = null;

    private Key maxKey = null;

    /**
     * Creates a new instance.
     * @param keyFunc The key-extractor.
     * @param store The backing store.
     */
    protected AbstractDirectOutOfOrderQueue(Function<Value, Key> keyFunc, OutOfOrderBackend<Value> store) {
        this.keyFunc = keyFunc;
        this.store = store;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public OutOfOrderStore.MergeContext<Value> merge() {
        return new MergeContext();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final boolean isMergeCursorOrdered() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final boolean mergeOnClose() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException {
        if ( !isOpen() )
            throw new IllegalStateException("Operation not permitted on closed OrderedIndex.");

        List<Value> result = new ArrayList<>();
        var iter = store.iterate();
        iter.forEachRemaining(e -> {
            if (predicate.test(e))
                result.add(e);
        });
        result.sort( Comparator.comparing(keyFunc) );
        return Cursor.wrap(result.iterator());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(final Predicate<Value> predicate,
                                final Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {
        return filter(predicate);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate, Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {
        final Predicate<Value> keyPred = v -> keyRange.contains(keyFunc.apply(v));
        return filter(keyPred.and(predicate));
    }


    @Override
    public AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
        try ( Cursor<Value> vals = new FilterCursor<>(Cursor.wrap(store.iterate()), v -> keyRange.contains(keyFunc.apply(v))).open() ) {
            return AggregationValues.create(aggregates,vals);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AggregationValues<Value> getAggregates(List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
        return AggregationValues.create(aggregates, store.iterate());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(Value value) throws IllegalStateException, IOException, BufferOverflowException {
        final Key key = keyFunc.apply(value);
        if (log.isTraceEnabled())
            log.trace("Inserting item: {} -> {}.", key, value);
        store.append(value);
        if ( minKey == null ) {
            minKey = maxKey = key;
        }
        else if ( minKey.compareTo(key) > 0 ) {
            minKey = key;
        }
        else if ( maxKey.compareTo(key) < 0 ) {
            maxKey = key;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Range<Key>> getKeyRange() {
        return minKey == null
                ? Optional.empty()
                : Optional.of( new Range<>(minKey,maxKey,true,true) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void close() throws IOException {
        store.close();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isOpen() {
        return store.isOpen();
    }

    /*
     *
     * INNER CLASSES
     *
     */

    /**
     * Implementation of the {@link OutOfOrderStore.MergeContext}. If the merge was successful,
     * {@link AbstractDirectOutOfOrderQueue#store} is cleared.
     */
    private class MergeContext extends AbstractMergeContext<Value> {

        @Override
        protected void successAction() throws IOException {
            store.clear();
            minKey = maxKey = null;
        }

        @Override
        protected void failureAction() {

        }

        @Override
        public Iterator<Value> iterate() throws IOException {
            return store.iterate();
        }
    }
}
