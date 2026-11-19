package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.window.CountWindow;

public class SlidingCountWindowAggregationOptimizationTest extends WindowAggregationOptimizationTest {

    @Override
    protected CountWindow createWindow(EPA src, long size, long jump) {
        return new CountWindow(src,size,jump);
    }
}
