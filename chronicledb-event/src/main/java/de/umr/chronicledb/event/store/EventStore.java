package de.umr.chronicledb.event.store;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.Index;
import de.umr.chronicledb.index.OrderedIndex;
import de.umr.event.Event;
import de.umr.event.schema.EventSchema;
import de.umr.jepc.v2.api.epa.EPA;

import java.io.IOException;

/**
 * Specialization of the {@link Index} interface for {@link Event Events}.
 */
public interface EventStore extends OrderedIndex<Long, Event> {

	/**
	 * @return The name of the stream.
	 */
	String getStreamName();

	/**
	 * @return The event schema of this index.
	 */
	EventSchema getSchema();

	/**
	 * Optimizes the given continuous query if possible. This is done
	 * by replacing sub-graphs of the given query with appropriate specialized
	 * {@link de.umr.chronicledb.event.ep.CursorSourceEPA } implementations.
	 * By default this method does nothing and simply returns the given query.
	 * @param query The query to optimize.
	 * @return The optimized query.
	 */
	default EPA optimizeEPA(EPA query) throws IOException {
		var okr = getKeyRange();

		if ( okr.isPresent() )
			return optimizeEPA(query, okr.orElseThrow() );
		else
			return query;
	}

	/**
	 * Optimizes the given continuous query if possible. This is done
	 * by replacing sub-graphs of the given query with appropriate specialized
	 * {@link de.umr.chronicledb.event.ep.CursorSourceEPA } implementations.
	 * By default this method does nothing and simply returns the given query.
	 * @param query The query to optimize.
	 * @param timeInterval The temporal scope to execute the query within.
	 * @return The optimized query.
	 */
	default EPA optimizeEPA(EPA query, Range<Long> timeInterval) throws IOException {
		return query;
	}

}
