package de.umr.chronicledb.event.store.tabPlus.ep;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.event.schema.EventSchema;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/**
 * This class implements a registry of available {@link EPAOptimization EPA optimizations}.
 * It automatically discovers optimizations and applies them to incoming queries.
 */
public class EPAOptimizer {

    /** The logger */
    private static final Logger log = LogManager.getLogger();

    /** The event store representation */
    private final TABPlusEventStoreComponents representation;

    /** The optimization registry */
    private final List<EPAOptimization> implementations = new ArrayList<>();

    /**
     * Creates a new instance
     * @param representation The backing event store.
     */
    public EPAOptimizer(TABPlusEventStoreComponents representation) {
        log.info("Registering EPA optimizations.");
        this.representation = representation;

        ServiceLoader<EPAOptimization> sl = ServiceLoader.load(EPAOptimization.class);
        sl.forEach(ei -> {
            log.info("Adding EPA optimization: {}", ei.getClass().getName());
            implementations.add(ei);
        });

        // Sort, place most complex sub-graphs first
        implementations.sort((l, r) ->
                Integer.compare(r.getQualifyingSubGraph().getDepth(), l.getQualifyingSubGraph().getDepth())
        );
    }

    /**
     * Optimizes the given query and returns the modified query graph.
     * @param query The query to optimize
     * @param timeInterval The time interval to consider for the query.
     * @return The optimized query graph.
     * @throws IOException On any I/O related error during optimization.
     */
    // TODO: There is hugh optimization potential here
    public EPA optimize(final EPA query, Range<Long> timeInterval) throws IOException {
        log.debug("Looking up optimizations for query: {}", query);

        for (EPAOptimization impl : implementations) {
            // Check if this optimization is applicable
            if (matches(impl.getQualifyingSubGraph(), query)) {
                var or = impl.maybeProcess(representation, query, timeInterval)
                        .map(c -> new CursorSourceEPA(
                                computeOutputSchema(query),
                                c
                        ));
                if (or.isPresent()) {
                    log.debug("Applying optimization: {}", impl.getClass().getName());
                    return or.get();
                }
            }
        }

        EPA result = query;

        // No optimization applied. Process inputs.
        for (int i = 0; i < query.getInputEPAs().length; i++) {
            result = result.replaceInput(i, optimize(query.getInputEPAs()[i], timeInterval));
        }
        return result;
    }

    /**
     * Computes the output schema for the given query.
     * @param in The query graph.
     * @return The output schema for the given query.
     */
    private EventSchema computeOutputSchema(EPA in) {
        if (in instanceof Stream) {
            return representation.getSchema();
        }

        EventSchema[] inSchemas = new EventSchema[in.getInputEPAs().length];

        for (int i = 0; i < inSchemas.length; i++) {
            inSchemas[i] = computeOutputSchema(in.getInputEPAs()[i]);
        }
        return in.computeOutputSchema(inSchemas);
    }

    /**
     * Checks whether a given query matches the template of a registered
     * optimization.
     * @param template The optimization's template
     * @param in The query to match
     * @return <code>true</code> if the given query matches the template, <code>false</code> otherwise.
     */
    private boolean matches(EPA template, EPA in) {
        if (!template.getClass().isAssignableFrom(in.getClass())
                || template.getInputEPAs().length != in.getInputEPAs().length)
            return false;
        else if (in instanceof Stream) {
            if (!representation.matchesSource((Stream) in))
                return false;
        }

        for (int i = 0; i < template.getInputEPAs().length; i++) {
            if (!matches(template.getInputEPAs()[i], in.getInputEPAs()[i]))
                return false;
        }
        return true;
    }


}
