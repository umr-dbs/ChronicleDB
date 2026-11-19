package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.EventCount;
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
import de.umr.jepc.v2.api.epa.window.CountWindow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kohsuke.MetaInfServices;

import java.util.List;

/**
 * This optimization processes sliding count window aggregations by exploiting materialized
 * aggregates of the event store.
 */
@MetaInfServices(EPAOptimization.class)
public class SlidingCountWindowAggregationOptimization extends AbstractWindowAggregationOptimization<CountWindow> {

    /**
     * The logger
     */
    private static final Logger log = LogManager.getLogger();

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Aggregator(
                new CountWindow(new Stream("DUMMY"), 1L),
                new First("DUMMY", "DUMMY")
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent>, SystemTimeEvent, AggregationSlide> createAlignedVisitor(TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, CountWindow window) {
        Aggregate<SystemTimeEvent,?,?> countAgg = store.getAggregateCompiler().compile(new EventCount()).getAggregateFunction();
        return new SlidingCountVisitorAligned(timeInterval,countAgg,aggregates,window);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey, SystemTimeEvent>, SystemTimeEvent, AggregationSlide> createUnalignedVisitor(TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, CountWindow window) {
        Aggregate<SystemTimeEvent,?,?> countAgg = store.getAggregateCompiler().compile(new EventCount()).getAggregateFunction();
        return new SlidingCountVisitorUnaligned(timeInterval,countAgg,aggregates,window);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean checkApplicability(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) {
        // This optimization is only applicable if there are no out-of-order events in the requested time interval ...
        if ( store.getOutOfOrderStore().getKeyRange().map(x -> x.overlaps(SystemTimeKey.mapKeyRangeReverse(timeInterval))).orElse(false) ) {
            log.debug("Cannot apply SlidingCountWindowAggregationOptimization because there exist unmerged out-of-order events in the requested time interval {}", timeInterval);
            return false;
        }
        // ... and if the event count aggregate is materialized
        else if ( !store.getAggregationOptimizer().getAvailableAggregates().contains(new EventCount()) ) {
            log.debug("Cannot apply SlidingCountWindowAggregationOptimization because the EventCount aggregate is not materialized.");
            return false;
        }
        return true;
    }
}
