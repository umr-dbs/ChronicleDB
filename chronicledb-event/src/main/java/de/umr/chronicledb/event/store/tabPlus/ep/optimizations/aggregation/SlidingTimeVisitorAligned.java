package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.jepc.v2.api.epa.window.TimeWindow;

import java.util.List;

/**
 * An implementation of the {@link SlidingTimeWindowVisitor} for aligned windows.
 * Those are time windows where the window size is a multiple of the window's jump parameter.
 * All aggregation values computed by this implementation cover jump time units:
 * For example:
 * s1: [0, j), s2: [j,2j), s3: [2j,3j), ...
 */
public final class SlidingTimeVisitorAligned extends SlidingTimeWindowVisitor {

    /** The time window */
    private final long jump;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param aggregates The aggregates to compute.
     * @param window The specified time window.
     */
    public SlidingTimeVisitorAligned(Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, TimeWindow window) {
        super(timeInterval, aggregates);
        this.jump = window.getJump();
    }

    /**
     * {@inheritDoc}
     */
    protected Range<SystemTimeKey> computeFirstSlide(SystemTimeKey firstTs) {
        long ts = firstTs.getTimestamp() / jump * jump;
        return SystemTimeKey.mapKeyRangeReverse(new Range<>(ts, ts+jump,true, false));
    }

    /**
     * {@inheritDoc}
     */
    protected Range<SystemTimeKey> computeNextSlide(Range<SystemTimeKey> current) {
        return SystemTimeKey.mapKeyRangeReverse(new Range<>( current.getUpper().getTimestamp(), current.getUpper().getTimestamp() + jump, true, false));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected AggregationSlide createResult(AggregationValues<SystemTimeEvent> values, Range<SystemTimeKey> slideRange) {
        return new AggregationSlide(values,slideRange);
    }
}
