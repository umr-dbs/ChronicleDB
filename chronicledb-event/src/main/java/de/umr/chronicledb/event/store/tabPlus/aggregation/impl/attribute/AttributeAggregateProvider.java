package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.Attribute;

import java.util.ServiceLoader;

/**
 * Interface for attribute aggregates. Those are aggregates that are computed
 * over single attributes (e.g., MAX(VALUE)). In order to add new custom
 * attribute aggregates this interface must be implemented and care must be
 * taken that the implementation is discovered by JAVA's {@link ServiceLoader}
 * mechanism.
 * <p>
 * A attribute aggregate is identified by a <b>unique</b> id (e.g. "MAX").
 * Implementors must take care of avoiding duplicate IDs. Otherwise this will
 * result in compile errors at runtime.
 */
public interface AttributeAggregateProvider {

	/**
	 * @return The system-wide unique ID of the attribute aggregate.
	 */
	String aggregateId();
	
	/**
	 * @return The id of an instance of this attribute aggregate
	 */
	default String getInstanceId(Attribute attribute) {
		return attribute.getName() + ":" + aggregateId();
	}

	/**
	 * Generates a {@link PersistentAggregate} instance.
	 * 
	 * @param attribute The specification of the attribute this aggregate is
	 *        computed on.
	 * 
	 * @return An executable instance of this aggregate including the
	 *         corresponding serializer.
	 */
	AttributeAggregateImpl<?,?,?> create(Attribute attribute);

	/**
	 * @param attribute The name of the attribute the resulting aggregate is based on.
	 * @return An new instance of the underlying attribute aggregate
	 */
	AttributeAggregate newInstance(String attribute);
}
