package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.window.CountWindow;
import de.umr.jepc.v2.api.epa.window.TimeWindow;

import java.util.Deque;
import java.util.List;

/**
 * An implementation of the {@link SlidingCountWindowVisitor} for aligned windows.
 * Those are time windows where the window size is a multiple of the window's jump parameter.
 * All aggregation values computed by this implementation cover jump time events:
 * For example:
 * s1: Agg(e_1, ..., e_j), s2: Agg(e_{j+1}, ..., e_{2j}), ...
 */
public final class SlidingCountVisitorAligned extends SlidingCountWindowVisitor {

    /** The window jump */
    private final long jump;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param countAgg The event count aggregate
     * @param aggregates The aggregates to compute.
     * @param window The specified count window.
     */
    public SlidingCountVisitorAligned(Range<SystemTimeKey> timeInterval, Aggregate<SystemTimeEvent,?,?> countAgg, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, CountWindow window) {
        super( timeInterval, countAgg, aggregates, window.getSize() + window.getJump()+1);
        this.jump = window.getJump();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected long computeNextCount() {
        return jump;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected AggregationSlide adjustRange(CountedAggregationSlide result, Deque<CountedAggregationSlide> deferred) {
        return new AggregationSlide(
                result.getValue(),
                new Range<>(
                        result.getTimeInterval().getLower(),
                        deferred.getFirst().getTimeInterval().getLower(),
                        true,
                        false)
        );
    }
}
