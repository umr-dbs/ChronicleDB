package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.window.TimeWindow;

public class SlidingTimeWindowAggregationOptimizationTest extends WindowAggregationOptimizationTest {

    @Override
    protected TimeWindow createWindow(EPA src, long size, long jump) {
        return new TimeWindow(src,size,jump);
    }
}
