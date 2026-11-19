package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.jepc.v2.api.epa.window.TimeWindow;

import java.util.List;


/**
 * An implementation of the {@link SlidingTimeWindowVisitor} for unaligned windows.
 * Those are time windows where the window size is a <b>not</b> multiple of the window's jump parameter.
 * The slides produced by this implementations cover alternating timespans:
 * For example:
 * Let j2 = (size % jump), j1 = jump - j2. Then, the timespans covered by the produced slides are as follows:
 * j2, j1, j2, j1, ...
 *
 * This way, the entire window can be assembled, and a jump forward simply consists of the eviction of the
 * oldest two slides and the insertion of two new slides.
 * See:
 * M. Seidemann, N. Glombiewski, M. Körber, and B. Seeger, “ChronicleDB: A High-Performance Event Store,” ACM Trans. Database Syst., vol. 44, no. 4, pp. 13:1--13:45, 2019.
 * for details.
 */
public class SlidingTimeVisitorUnaligned extends SlidingTimeWindowVisitor {

    /** The global jump value */
    private final long jump;

    /** The two jump values **/
    private final long[] jumps = {0L,0L};

    /** The index deciding which jump to use */
    private int idx = 1;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param aggregates The aggregates to compute.
     * @param window The specified time window.
     */
    public SlidingTimeVisitorUnaligned(Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, TimeWindow window) {
        super(timeInterval, aggregates);
        this.jump = window.getJump();
        jumps[0] = (window.getSize()%window.getJump());
        jumps[1] = window.getJump() - jumps[0];
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected Range<SystemTimeKey> computeFirstSlide(SystemTimeKey firstTs) {
        long ts = firstTs.getTimestamp() / jump * jump;
        return SystemTimeKey.mapKeyRangeReverse(new Range<>(ts, ts+jumps[1],true, false));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected Range<SystemTimeKey> computeNextSlide(Range<SystemTimeKey> current) {
        idx = (idx+1)%2;
        return SystemTimeKey.mapKeyRangeReverse(new Range<>(current.getUpper().getTimestamp(), current.getUpper().getTimestamp() + jumps[idx], true, false));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected AggregationSlide createResult(AggregationValues<SystemTimeEvent> values, Range<SystemTimeKey> slideRange) {
        return idx == 0
            // Those are the timestamps for the result
            ? new AggregationSlide(
                values,
                new Range<>(new SystemTimeKey(slideRange.getUpper().getTimestamp()-jump, Long.MIN_VALUE), slideRange.getUpper(),true,false)
            )
            // Irrelevant
            : new AggregationSlide(values,slideRange);
    }
}
