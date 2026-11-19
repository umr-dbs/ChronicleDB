package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation.*;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.Aggregator;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.api.epa.aggregates.First;
import de.umr.jepc.v2.api.epa.window.TimeWindow;
import org.kohsuke.MetaInfServices;

import java.util.List;

/**
 * This optimization processes sliding time window aggregations by exploiting materialized
 * aggregates of the event store.
 */
@MetaInfServices(EPAOptimization.class)
public class SlidingTimeWindowAggregationOptimization extends AbstractWindowAggregationOptimization<TimeWindow> {

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Aggregator(
                new TimeWindow(new Stream("DUMMY"), 1L),
                new First("DUMMY", "DUMMY")
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent>, SystemTimeEvent, AggregationSlide> createAlignedVisitor(TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, TimeWindow window) {
        return new SlidingTimeVisitorAligned(timeInterval, aggregates, window);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent>, SystemTimeEvent, AggregationSlide> createUnalignedVisitor(TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, TimeWindow window) {
        return new SlidingTimeVisitorUnaligned(timeInterval, aggregates, window);
    }
}
