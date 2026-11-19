package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public abstract class AbstractIndexedOutOfOrderQueue<Key extends Comparable<Key>, Value, T extends OutOfOrderBackend<Value>>  implements OutOfOrderStore<Key,Value> {

    private static final Logger log = LogManager.getLogger();

    /** The key extractor */
    private final Function<Value, Key> keyFunc;

    /** The backing store */
    protected final T store;

    /** Index for elements */
    private final NavigableSet<ElementOffsetPair<Key>> elementIndex;

    public AbstractIndexedOutOfOrderQueue(Function<Value, Key> keyFunc, T store) throws IOException {
        this.keyFunc = keyFunc;
        Comparator<ElementOffsetPair<Key>> comp = Comparator
                .comparing((Function<ElementOffsetPair<Key>, Key>) ElementOffsetPair::getElement)
                .thenComparingInt(ElementOffsetPair::getOffset);
        this.elementIndex = new TreeSet<>(comp);
        this.store = store;

        var elements = store.iterateWithOffsets();
        while ( elements.hasNext() ) {
            ElementOffsetPair<Value> next = elements.next();
            elementIndex.add(new ElementOffsetPair<>(keyFunc.apply(next.getElement()), next.getOffset()));
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MergeContext<Value> merge() {
        return new Merger();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isMergeCursorOrdered() {
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean mergeOnClose() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(Value value) throws IllegalStateException, IOException, BufferOverflowException {
        final Key key = keyFunc.apply(value);
        if (log.isTraceEnabled())
            log.trace("Inserting item: {} -> {}.", key, value);
        int offset = store.append(value);
        elementIndex.add(new ElementOffsetPair<>(key, offset));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate,
                                      Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {
        if ( !isOpen() )
            throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

        List<Value> result = new ArrayList<>();
        for ( ElementOffsetPair<Key> p : extractRange(keyRange) ) {
            Value v = store.getFromOffset(p.getOffset());
            if (predicate.test(v))
                result.add(v);
        }
        return Cursor.wrap(result.iterator());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates)
            throws IllegalStateException, IOException {
        if (!isOpen())
            throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

        final Iterator<ElementOffsetPair<Key>> src = extractRange(keyRange).iterator();

        Iterator<Value> vIter = new Iterator<>() {
            @Override
            public boolean hasNext() {
                return src.hasNext();
            }

            @Override
            public Value next() {
                try {
                    return store.getFromOffset(src.next().getOffset());
                } catch ( IOException ioex ) {
                    throw new WrappingIOException(ioex);
                }
            }
        };

        try {
            return AggregationValues.create(aggregates, vIter);
        } catch ( WrappingIOException wio ) {
            throw new IOException("Error computing aggregates", wio.getCause());
        }
    }

    private NavigableSet<ElementOffsetPair<Key>> extractRange(Range<Key> keyRange) {
        ElementOffsetPair<Key> lower = new ElementOffsetPair<>(keyRange.getLower(),keyRange.isLowerInclusive() ? 0 : Integer.MAX_VALUE);
        ElementOffsetPair<Key> upper = new ElementOffsetPair<>(keyRange.getUpper(),keyRange.isUpperInclusive() ? Integer.MAX_VALUE : 0 );

        return elementIndex.subSet(
                lower,
                keyRange.isLowerInclusive(),
                upper,
                keyRange.isUpperInclusive());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Range<Key>> getKeyRange() {
        if (elementIndex.isEmpty())
            return Optional.empty();
        return Optional.of(new Range<>(elementIndex.first().getElement(), elementIndex.last().getElement(), true, true));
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
    private class Merger extends AbstractMergeContext<Value> {

        @Override
        protected void successAction() throws IOException {
            elementIndex.clear();
            store.clear();
        }

        @Override
        protected void failureAction() {

        }

        @Override
        public Iterator<Value> iterate() {
            final var offsets = elementIndex.iterator();
            return new Iterator<>() {

                @Override
                public boolean hasNext() {
                    return offsets.hasNext();
                }

                @Override
                public Value next() {
                    try {
                        return store.getFromOffset(offsets.next().getOffset());
                    } catch (IOException ioException) {
                        throw  new WrappingIOException(ioException);
                    }
                }
            };
        }
    }
}
