package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.event.Event;
import de.umr.expressions.definition.logical.True;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.api.epa.window.TimeWindow;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.Optional;

/**
 * This is an extension of the {@link FilterOptimization} that allows a
 * {@link TimeWindow} to be placed between the source and the filter.
 */
@MetaInfServices(EPAOptimization.class)
public class TimeWindowFilterOptimization extends FilterOptimization {

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Filter(
                new TimeWindow(
                    new Stream("DUMMY"),
                    42),
                new True()
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) throws IOException {
        Filter f = (Filter) query;
        TimeWindow tw = (TimeWindow) f.getInputEPAs()[0];
        var strippedWindow = new Filter( tw.getInputEPAs()[0], f.getCondition() );
        return super.maybeProcess(store,strippedWindow,timeInterval)
                .map(c -> new MapperCursor<>(c, e ->
                    e.window(
                    (e.getT1() / tw.getJump()) * tw.getJump(),
                    ((e.getT1() + tw.getSize()) / tw.getJump()) * tw.getJump())
                ));
    }

}
