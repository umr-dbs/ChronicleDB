package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.IOFunction;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation.AggregateMapping;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation.AggregationSlide;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation.SlideTree;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.event.Event;
import de.umr.event.impl.SimpleEvent;
import de.umr.jepc.v2.api.epa.Aggregator;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.window.Window;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * This optimization processes sliding window aggregations by exploiting materialized
 * aggregates of the event store.
 */
abstract class AbstractWindowAggregationOptimization<T extends Window> implements EPAOptimization {

    /**
     * The logger
     */
    private static final Logger log = LogManager.getLogger();

    /**
     * Checks additional preconditions that are required to execute the optimization.
     * @param store        The event store description.
     * @param query        The query part to optimize.
     * @param timeInterval The temporal scope to execute the query within.
     * @return <code>true</code> if the optimization is applicable, <code>false</code> otherwise.
     */
    protected boolean checkApplicability(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) {
        return true;
    }

    /**
     * Creates a visitor for aligned windows (i.e., size is a multiple of jump)
     * @param store The event store description.
     * @param timeInterval The temporal scope to execute the query within.
     * @param aggregates The aggregates to compute.
     * @param window The window specification.
     * @return The visitor to use for aligned windows.
     */
    protected abstract TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey,SystemTimeEvent>,SystemTimeEvent,AggregationSlide> createAlignedVisitor(
            TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, T window
    );

    /**
     * Creates a visitor for unaligned windows (i.e., size is <b>not</b> a multiple of jump)
     * @param store The event store description.
     * @param timeInterval The temporal scope to execute the query within.
     * @param aggregates The aggregates to compute.
     * @param window The window specification.
     * @return The visitor to use for unaligned windows.
     */
    protected abstract TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<SystemTimeKey,SystemTimeEvent>,SystemTimeEvent,AggregationSlide> createUnalignedVisitor(
            TABPlusEventStoreComponents store, Range<SystemTimeKey> timeInterval, List<Aggregate<SystemTimeEvent, ?, ?>> aggregates, T window
    );

    /**
     * {@inheritDoc}
     */
    @Override
    public final Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) {
        Aggregator agg = (Aggregator) query;
        T window = (T) agg.getInputEPAs()[0];

        List<Aggregate<SystemTimeEvent, ?, ?>> aggregates = new ArrayList<>();

        // Check if all aggregates are materialized within the store
        for (var a : agg.getAggregates()) {
            var check = AggregateMapping.map(a);
            if (!check.isPresent() || !store.getAggregationOptimizer().getAvailableAggregates().contains(check.orElseThrow())) {
                log.debug("Cannot apply SlidingTimeWindowAggregationOptimization because of unsupported aggregate: {}", a);
                return Optional.empty();
            } else {
                // Map to physical aggregate
                Set<EventAggregate> optimized = store.getAggregationOptimizer().optimize(check.orElseThrow());
                if (optimized.size() != 1) {
                    log.debug("Cannot apply SlidingTimeWindowAggregationOptimization because of unsupported compound aggregate: {}->{}", a, optimized);
                    return Optional.empty();
                }
                aggregates.add(store.getAggregateCompiler().compile(optimized.iterator().next()).getAggregateFunction());
            }
        }

        if ( !checkApplicability(store, query, timeInterval) ) {
            return Optional.empty();
        }


        final int payloadSize = aggregates.size();
        final var oooRange = store.getOutOfOrderStore().getKeyRange().orElse(null);

        // Aggregation values to event payload
        final IOFunction<AggregationValues<SystemTimeEvent>, Object[]> payloadFunction = src -> {
            Object[] result = new Object[payloadSize];
            int i = 0;
            for (var a : aggregates) {
                result[i++] = src.getAggregationValue(a).orElseThrow();
            }
            return result;
        };

        // Out-of-order function
        final IOFunction<Range<SystemTimeKey>,AggregationValues<SystemTimeEvent>> oooFunction = range ->
                store.getOutOfOrderStore().getAggregates(range, aggregates);

        var mappedInterval = SystemTimeKey.mapKeyRangeReverse(timeInterval);

        Cursor<Event> result;
        // Is the window size a multiple of the window jump?
        if ( window.getSize() % window.getJump() == 0 ) {
            result = new AlignedCursor(
                window,
                store.getPrimaryIndex().visitTree(
                    createAlignedVisitor(store, mappedInterval, aggregates, window)
                ),
                oooRange,
                oooFunction,
                payloadFunction
            );
        }
        else {
            result = new UnalignedCursor(
                    window,
                    store.getPrimaryIndex().visitTree(
                            createUnalignedVisitor(store, mappedInterval, aggregates, window)
                    ),
                    oooRange,
                    oooFunction,
                    payloadFunction
            );
        }
        return Optional.of(result);
    }

    /**
     * This cursor produces result events in cases where the
     * window size is a multiple of the window's jump.
     */
    private static class AlignedCursor extends AbstractCursor<Event> {
        final Range<SystemTimeKey> oooKeyRange;
        final IOFunction<Range<SystemTimeKey>, AggregationValues<SystemTimeEvent>> oooFunction;
        final IOFunction<AggregationValues<SystemTimeEvent>, Object[]> payloadFunction;
        final Cursor<AggregationSlide> primaryCursor;
        final SlideTree slideTree;

        private AlignedCursor(Window w,
                              Cursor<AggregationSlide> primaryCursor,
                              Range<SystemTimeKey> oooKeyRange,
                              IOFunction<Range<SystemTimeKey>, AggregationValues<SystemTimeEvent>> oooFunction,
                              IOFunction<AggregationValues<SystemTimeEvent>, Object[]> payloadFunction) {
            this.oooKeyRange = oooKeyRange;
            this.oooFunction = oooFunction;
            this.payloadFunction = payloadFunction;
            this.primaryCursor = primaryCursor;
            this.slideTree = new SlideTree(w.getSize()/ w.getJump());
        }

        @Override
        protected Optional<Event> computeNext() throws IOException {
            if (!primaryCursor.hasNext())
                return Optional.empty();

            var primarySlide = primaryCursor.next();
            var value = primarySlide.getValue();
            if ( oooKeyRange != null && oooKeyRange.overlaps(primarySlide.getTimeInterval()) ) {
                value = oooFunction.apply(primarySlide.getTimeInterval()).merge(value);
            }
            var result = slideTree.update(value);
            return Optional.of(new SimpleEvent(payloadFunction.apply(result), primarySlide.getTimeInterval().getLower().getTimestamp(), primarySlide.getTimeInterval().getUpper().getTimestamp()));
        }

        @Override
        protected Optional<Event> doOpen() throws IOException {
            primaryCursor.open();
            return computeNext();
        }

        @Override
        protected void doClose() throws IOException {
            primaryCursor.close();
        }
    }

    /**
     * This cursor produces result events in cases where the
     * window size is <b>not</b> a multiple of the window's jump.
     */
    private static class UnalignedCursor extends AbstractCursor<Event> {
        final Range<SystemTimeKey> oooKeyRange;
        final IOFunction<Range<SystemTimeKey>, AggregationValues<SystemTimeEvent>> oooFunction;
        final IOFunction<AggregationValues<SystemTimeEvent>, Object[]> payloadFunction;
        final Cursor<AggregationSlide> primaryCursor;
        final SlideTree slideTree;

        private UnalignedCursor(Window w,
                              Cursor<AggregationSlide> primaryCursor,
                              Range<SystemTimeKey> oooKeyRange,
                              IOFunction<Range<SystemTimeKey>, AggregationValues<SystemTimeEvent>> oooFunction,
                              IOFunction<AggregationValues<SystemTimeEvent>, Object[]> payloadFunction) {
            this.oooKeyRange = oooKeyRange;
            this.oooFunction = oooFunction;
            this.payloadFunction = payloadFunction;
            this.primaryCursor = primaryCursor;
            this.slideTree = new SlideTree(w.getSize()/w.getJump()*2+1);
        }

        @Override
        protected Optional<? extends Event> computeNext() throws IOException {
            if (!primaryCursor.hasNext())
                return Optional.empty();

            // Complete slide and output result
            var primarySlide = primaryCursor.next();
            var value = primarySlide.getValue();
            if ( oooKeyRange != null && oooKeyRange.overlaps(primarySlide.getTimeInterval()) ) {
                value = oooFunction.apply(primarySlide.getTimeInterval()).merge(value);
            }
            var result = Optional.of(new SimpleEvent(
                    payloadFunction.apply(slideTree.update(value)),
                    primarySlide.getTimeInterval().getLower().getTimestamp(),
                    primarySlide.getTimeInterval().getUpper().getTimestamp()));

            // Insert first part of next slide
            if ( primaryCursor.hasNext() ) {
                var next= primaryCursor.next();
                var nextValue = next.getValue();
                if ( oooKeyRange != null && oooKeyRange.overlaps(next.getTimeInterval()) ) {
                    nextValue = oooFunction.apply(next.getTimeInterval()).merge(nextValue);
                }
                slideTree.update(nextValue);
            }
            return result;
        }

        @Override
        protected Optional<? extends Event> doOpen() throws IOException {
            primaryCursor.open();
            if ( !primaryCursor.hasNext() )
                return Optional.empty();

            // Insert a first part of first slide
            slideTree.update(primaryCursor.next().getValue());
            return computeNext();
        }

        @Override
        protected void doClose() throws IOException {
            primaryCursor.close();
        }
    }
}
