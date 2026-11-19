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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for a visitor that exploits materialized aggregates to produce a series
 * of aggregation values.
 * The visitor first moves to the first event falling into the given time interval.
 * From there, aggregates are computed by walking up the tree, exploiting materialized
 * aggregates wherever possible.
 * The timeframe over which the next aggregation value is computed is controlled via the two
 * abstract functions {@link #computeFirstSlide(long)} and {@link #computeNextSlide(Range)}.
 *
 * <b></b>It must be ensured that all the to-be-computed aggregates are materialized within the primary index.</b>
 *
 */
abstract class SlidingTimeWindowVisitor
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
     * The aggregate to compute
     */
    private final List<Aggregate<SystemTimeEvent, ?, ?>> aggregates;

    /**
     * List of collected leaf values to aggregate them in one go
     */
    private final List<SystemTimeEvent> leafValues = new ArrayList<>();

    /**
     * The aggregate accumulator
     */
    private AggregationValues<SystemTimeEvent> accum;

    /**
     * The timespan covered by the currently processed slide
     */
    private Range<SystemTimeKey> slideRange;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param aggregates The aggregates to compute.
     */
    public SlidingTimeWindowVisitor(Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates) {
        this.timeInterval = timeInterval;
        this.aggregates = aggregates;
        this.aggregateFactory = new AggregationValues.Factory<>(aggregates);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent> ie, Mutable<AggregationSlide> result) {
        // Init phase -> Walk down to begin of the key-range
        if (accum == null) {
            if (timeInterval.isLeftOf(ie.getKeyRange()))
                return Navigate.TERMINATE;
            else if (timeInterval.isRightOf(ie.getKeyRange()))
                return Navigate.NEXT;
            else
                return Navigate.DOWN;
        }
        // We are on our way up - this entry was processed proceed completely -> move right
        else if (move == Navigate.UP) {
            return Navigate.NEXT;
        }
        // We moved right or are on our way down
        else {
            // If this entry is fully within the slide to compute, simple merge the aggregates
            if ( slideRange.contains(ie.getKeyRange()) ) {
                accum = accum.merge(ie.getAggregates().extract(aggregates));
                return Navigate.NEXT;
            // On a temporal overlap, move down
            } else
                return Navigate.DOWN;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Navigate visitElement(Navigate move, SystemTimeEvent value, Mutable<AggregationSlide> result) {
        final SystemTimeKey key = new SystemTimeKey(value);
        // In this case, we are either looking for the start of the key-range or moved beyond
        if (!timeInterval.contains(key) ) {
            return accum == null ? Navigate.NEXT : Navigate.TERMINATE;
        }
        // Initialize
        else if ( accum == null ) {
            accum = aggregateFactory.empty();
            this.slideRange = computeFirstSlide(key);
        }

        // New result
        if ( !slideRange.contains(key) ) {
            // Return result
            result.set(createResult(
                    accum.merge(aggregateFactory.create(leafValues.iterator())),
                    slideRange
            ));
            // Initialize next slide
            slideRange = computeNextSlide(slideRange);
            accum = aggregateFactory.empty();
            leafValues.clear();
        }
        // Add current value
        leafValues.add(value);
        // If we are out of the specified time interval,  terminate
        return !timeInterval.contains(slideRange) ? Navigate.TERMINATE : Navigate.NEXT;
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
     * Computes the time interval covered by the first slide based
     * on the given timestamp. The timestamp represents the timestamp
     * of the first event falling into the specified {@link #timeInterval}.
     * @param firstTs The timestamp of the first event falling into the specified {@link #timeInterval}.
     * @return The time interval covered by the first slide.
     */
    protected abstract Range<SystemTimeKey> computeFirstSlide(SystemTimeKey firstTs);

    /**
     * Computes the time interval covered by the next slide based on
     * the interval of the current slide.
     * @param current The time interval covered by the current slide.
     * @return The time interval covered by the next slide.
     */
    protected abstract Range<SystemTimeKey> computeNextSlide(Range<SystemTimeKey> current);

    /**
     * Creates an aggregation slide from the current accumulator and adjusts the timestamps
     * accordingly.
     * @param values The aggregate accumulator.
     * @param slideRange The actual time interval of the slide.
     * @return An aggregation slide from the current accumulator and adjusts the timestamps
     */
    protected abstract AggregationSlide createResult(AggregationValues<SystemTimeEvent> values, Range<SystemTimeKey> slideRange);
}
