package de.umr.chronicledb.event.store.tabPlus.ep;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.event.Event;
import de.umr.jepc.v2.api.epa.EPA;

import java.io.IOException;
import java.util.Optional;

/**
 * Interface for optimized implementations of {@link EPA EPAs}.
 * In some cases, event stores can process EP queries more efficiently than
 * simply replaying the entire stream into an online engine.
 * This interface is the basis for such implementations.
 */
public interface EPAOptimization {

    /**
     * This method returns a sample-graph of {@link EPA EPAs} that is
     * used to match actual (parts of) queries to optimized implementations.
     * The concrete parameters are of no interest. The matching only considers
     * the classes of the contained {@link EPA EPAs}.
     *
     * @return An example graph of queries that are subject to this optimization.
     */
    EPA getQualifyingSubGraph();

    /**
     * Optimizes the given concrete query/query part. It is ensured that only
     * queries matching the structure of {@link #getQualifyingSubGraph()} are handed
     * to this method.
     *
     * @param store        The event store description.
     * @param query        The query part to optimize.
     * @param timeInterval The temporal scope to execute the query within.
     * @return The results of the optimized query, or an empty {@link Optional} if this optimization is
     * not applicable due to the actual query parameters.
     */
    Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) throws IOException;
}
