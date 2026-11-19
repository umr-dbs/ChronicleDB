package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.window.CountWindow;

import java.util.*;

/**
 * Base class for a visitor that exploits materialized aggregates to produce a series
 * of aggregation values.
 * The visitor first moves to the first event falling into the given time interval.
 * From there, aggregates are computed by walking up the tree, exploiting materialized
 * aggregates wherever possible.
 * The number of events over which the next aggregation value is computed is controlled via the
 * abstract function {@link #computeNextCount()}.
 *
 * <b></b>It must be ensured that all the to-be-computed aggregates are materialized within the primary index.</b>
 *
 */
abstract class SlidingCountWindowVisitor
        implements TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent>, SystemTimeEvent, AggregationSlide> {

    /**
     * The key range to apply this visitor to
     */
    private final Range<SystemTimeKey> timeInterval;

    /**
     * The aggregate factory
     */
    private final AggregationValues.Factory<SystemTimeEvent> aggregateFactory;

    /**
     * The global event count aggregate
     */
    private final Aggregate<SystemTimeEvent,?,?> countAgg;

    /**
     * The aggregate to compute
     */
    private final List<Aggregate<SystemTimeEvent, ?, ?>> aggregates;

    /**
     * List of collected leaf values to aggregate them in one go
     */
    private final List<SystemTimeEvent> leafValues = new ArrayList<>();

    /**
     * We need to defer the output due to the strange count window semantics in JEPC
     */
    private final Deque<CountedAggregationSlide> deferred = new ArrayDeque<>();

    private final long flushCount;

    /**
     * The aggregate accumulator
     */
    private AggregationValues<SystemTimeEvent> accum;

    /**
     * The number of events already processed.
     */
    private long currentCount = 0;

    /**
     * The timespan covered by the currently processed slide.
     */
    private long nextCount = 0;

    private long totalQueueCount;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param countAgg The global event count aggregate.
     * @param aggregates The aggregates to compute.
     * @param flushCount The number of events to buffer before flushing a slide.
     */
    SlidingCountWindowVisitor(Range<SystemTimeKey> timeInterval, Aggregate<SystemTimeEvent,?,?> countAgg, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, long flushCount) {
        this.timeInterval = timeInterval;
        this.countAgg = countAgg;
        this.aggregates = aggregates;
        this.totalQueueCount = 0L;
        this.aggregateFactory = new AggregationValues.Factory<>(aggregates);
        this.flushCount = flushCount;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent> ie, Mutable<AggregationSlide> result) {
        long c = (Long) ie.getAggregates().getAggregationValue(countAgg).orElseThrow();

        // Init phase -> Walk down to begin of the key-range
        if (accum == null) {
            if (timeInterval.isLeftOf(ie.getKeyRange()))
                return Navigate.TERMINATE;
            else if (timeInterval.isRightOf(ie.getKeyRange()))
                return Navigate.NEXT;
            else
                return Navigate.DOWN;
        }
        // We are on our way up - this entry was processed proceed right
        else if (move == Navigate.UP) {
            return Navigate.NEXT;
        }
        // We moved right or we are on our way down
        else {
            // If this entry is fully within the slide to compute, simple merge the aggregates
            // Do a less than in order to move down if it is completely aligned
            if (currentCount + c < nextCount) {
                accum = accum.merge(ie.getAggregates().extract(aggregates));
                currentCount += c;
                return Navigate.NEXT;
            // else move down
            } else
                return Navigate.DOWN;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Navigate visitElement(Navigate move, SystemTimeEvent value, Mutable<AggregationSlide> result) {
        final var key = new SystemTimeKey(value);
        // Init phase - we are looking for the first element within the key range.
        // If we are out of the specified time interval,  terminate
        if (!timeInterval.contains(key) ) {
            return accum == null ? Navigate.NEXT : Navigate.TERMINATE;
        }
        else if ( accum == null ) {
            accum = aggregateFactory.empty();
            this.nextCount = computeNextCount();
        }

        currentCount++;
        leafValues.add(value);

        if ( currentCount >= nextCount ) {
            deferred.add(new CountedAggregationSlide(
                    accum.merge(aggregateFactory.create(leafValues.iterator())),
                    new Range<>(key, new SystemTimeKey(Long.MAX_VALUE,Long.MAX_VALUE), true, true),
                    currentCount
            ));
            totalQueueCount += currentCount;

            currentCount = 0;
            accum = aggregateFactory.empty();
            nextCount = computeNextCount();
            leafValues.clear();
        }

        // Return result
        if ( totalQueueCount+currentCount >= flushCount ) {
            var tmp = deferred.remove();
            totalQueueCount -= tmp.eventCount;
            result.set( adjustRange(tmp, deferred) );
        }
        return Navigate.NEXT;

    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Navigate illegalMove(Navigate requested, Mutable<AggregationSlide> result) {
        // If we make an illegal move during the init phase (accum == null) or
        // we made an illegal move other than NEXT (e.g., trying to move above the root)
        // we are done.
        if (accum == null || requested != Navigate.NEXT)
            return Navigate.TERMINATE;
        // Otherwise we need to walk up one level.
        return Navigate.UP;
    }

    /**
     * Computes the number of events to include in the next slide.
     * @return The number of events to include in the next slide.
     */
    protected abstract long computeNextCount();

    /**
     * Adjusts the time ragne of the given slide before publishing it.
     * @param result The slide to publish.
     * @param deferred The queue of remaining deferred slides.
     * @return An aggregation slide with appropriate time range.
     */
    protected abstract AggregationSlide adjustRange( CountedAggregationSlide result, Deque<CountedAggregationSlide> deferred );

    /**
     * An extension of the {@link AggregationSlide} that additionally
     * stores the number of events it was computed from. This
     * is required to track the total number of buffered events.
     */
    protected static class CountedAggregationSlide extends AggregationSlide {

        /** The event count */
        private final long eventCount;

        /**
         * Creates a new instance
         * @param value The aggregation values of this slide.
         * @param timeInterval The time interval of this slide.
         * @param eventCount The number of events this slide is based on.
         */
        public CountedAggregationSlide(AggregationValues<SystemTimeEvent> value, Range<SystemTimeKey> timeInterval, long eventCount) {
            super(value, timeInterval);
            this.eventCount = eventCount;
        }
    }
}
