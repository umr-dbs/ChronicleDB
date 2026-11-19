package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.window.CountWindow;

import java.util.Deque;
import java.util.List;

/**
 * An implementation of the {@link SlidingCountWindowVisitor} for unaligned windows.
 * Those are time windows where the window size is <b>not</b> a multiple of the window's jump parameter.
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
public final class SlidingCountVisitorUnaligned extends SlidingCountWindowVisitor {

    /** The two jump values **/
    private final long[] jumps = {0L,0L};

    /** The index deciding which jump to use */
    private int idx = 0;

    /**
     * Creates a new instance
     * @param timeInterval The time interval.
     * @param countAgg The event count aggregate
     * @param aggregates The aggregates to compute.
     * @param window The specified count window.
     */
    public SlidingCountVisitorUnaligned(Range<SystemTimeKey> timeInterval, Aggregate<SystemTimeEvent,?,?> countAgg, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, CountWindow window) {
        super(timeInterval, countAgg, aggregates, window.getSize() + window.getJump());
        jumps[0] = (window.getSize()%window.getJump());
        jumps[1] = window.getJump() - jumps[0];
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected long computeNextCount() {
        idx = (idx+1)%2;
        return jumps[idx];
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected AggregationSlide adjustRange(CountedAggregationSlide result, Deque<CountedAggregationSlide> deferred) {
        var fst = deferred.remove();
        try {
            return new AggregationSlide(
                    result.getValue(),
                    new Range<>(
                            result.getTimeInterval().getLower(),
                            deferred.getFirst().getTimeInterval().getLower(),
                            true,
                            false
                    ));
        } finally {
            deferred.addFirst(fst);
        }
    }
}
