package de.umr.chronicledb.event.ep;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.OutOfOrderBackend;
import de.umr.event.Event;
import de.umr.event.schema.EventSchema;
import de.umr.event.schema.IncompatibleTypeException;
import de.umr.event.schema.SchemaException;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;

import java.util.concurrent.atomic.AtomicLong;

/**
 * This EPA serves as a replacement for (partial) query
 * graphs that were optimized through an {@link de.umr.chronicledb.event.store.EventStore event store's}
 * {@link de.umr.chronicledb.event.store.EventStore#optimizeEPA(EPA)} method.
 */
public class CursorSourceEPA extends Stream {

    private static final AtomicLong nameCounter = new AtomicLong();

    private static String nextName() {
        return "ChronicleStream-" + nameCounter.incrementAndGet();
    }


    /** The output schema */
    private final EventSchema outputSchema;

    /** The cursor providing the results for the optimized subquery */
    private final Cursor<Event> cursor;

    /**
     * Creates a new instance
     * @param outputSchema The output schema
     * @param cursor The results of the optimized subquery
     */
    public CursorSourceEPA(EventSchema outputSchema, Cursor<Event> cursor) {
        super(nextName());
        this.outputSchema = outputSchema;
        this.cursor = cursor;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA[] getInputEPAs() {
        return new EPA[0];
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setInput(int i, EPA epa) {
        throw new IllegalArgumentException("No input to set on CursorSource EPAs");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EventSchema computeOutputSchema(EventSchema... eventSchemas) throws SchemaException, IncompatibleTypeException {
        return outputSchema;
    }

    public EventSchema getOutputSchema() {
        return outputSchema;
    }

    /**
     * @return The results of the optimized subquery
     */
    public Cursor<Event> getCursor() {
        return cursor;
    }
}
