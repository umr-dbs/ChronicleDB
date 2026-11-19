package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.Optional;

/**
 * This replacement simply replaces a {@link Stream} EPA with a corresponding
 * {@link de.umr.chronicledb.event.ep.CursorSourceEPA} that provides access
 * to the event store.
 */
@MetaInfServices
public class SourceOptimization implements EPAOptimization {

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Stream("DUMMY");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) throws IOException {
        return Optional.of(store.getStore().scan(timeInterval));
    }
}
