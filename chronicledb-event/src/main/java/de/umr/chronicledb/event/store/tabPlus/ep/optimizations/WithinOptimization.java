package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.addons.epa.Within;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.Optional;

/**
 * This extends {@link SourceOptimization} to optimize a {@link Within} sitting directly on a
 * {@link Stream}.
 */
@MetaInfServices(EPAOptimization.class)
public class WithinOptimization extends SourceOptimization {

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Within(new Stream("DUMMY"), 0, 1);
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
