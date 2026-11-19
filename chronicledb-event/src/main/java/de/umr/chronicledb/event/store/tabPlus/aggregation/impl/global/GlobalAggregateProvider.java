package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.EventSchema;

import java.util.ServiceLoader;

/**
 * Interface for global aggregates. Those are aggregates that do not depend on a
 * single attributes (e.g., the total event count). In order to add new custom
 * global aggregates this interface must be implemented and care must be taken
 * that the implementation is discovered by JAVA's {@link ServiceLoader}
 * mechanism.
 * <p>
 * A global aggregate is identified by a <b>unique</b> id (e.g. "COUNT").
 * Implementors must take care of avoiding duplicate IDs. Otherwise this will
 * result in compile errors at runtime.
 */
public interface GlobalAggregateProvider {

	/**
	 * @return The unique ID of the aggregate.
	 */
	String aggregateId();

	/**
	 * Generates a {@link PersistentAggregate} instance.
	 * 
	 * @param schema
	 *            The schema of the events this aggregate is computed on.
	 * @return An executable instance of this aggregate including the
	 *         corresponding serializer.
	 */
	PersistentAggregate<SystemTimeEvent, ?, ?> create(EventSchema schema);

	/**
	 * @return The id of an instance of this aggregate
	 */
	default String getInstanceId() {
		return ":" + aggregateId();
	}
	
	/**
	 * @return An new instance of the underlying global aggregate
	 */
	GlobalAggregate newInstance();

}
