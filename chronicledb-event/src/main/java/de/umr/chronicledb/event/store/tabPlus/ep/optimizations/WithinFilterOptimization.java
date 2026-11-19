package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.event.Event;
import de.umr.expressions.definition.logical.True;
import de.umr.jepc.v2.addons.epa.Within;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.Optional;

/**
 * This is an extension of the {@link FilterOptimization} that allows a
 * {@link Within} to be placed around the filter.
 */
@MetaInfServices(EPAOptimization.class)
public class WithinFilterOptimization extends FilterOptimization {

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Within(
                new Filter(new Stream("DUMMY"), new True()),
                0, 1
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) throws IOException {
        Within w = (Within) query;
        // This overrides the temporalRange given in the query description. Consider intersecting the ranges.
        return super.maybeProcess(store, w.getInputEPAs()[0], new Range<>(w.getStart(), w.getEnd(), true, true));
    }
}