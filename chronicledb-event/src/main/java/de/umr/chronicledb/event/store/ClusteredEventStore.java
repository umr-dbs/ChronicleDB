package de.umr.chronicledb.event.store;

import de.umr.chronicledb.index.ClusteredIndex;
import de.umr.event.Event;
import de.umr.event.schema.EventSchema;

public interface ClusteredEventStore extends ClusteredIndex<Long, Event> {

    /**
     * @return The name of the stream.
     */
    String getStreamName();

    /**
     * @return The event schema of this index.
     */
    EventSchema getSchema();

}
