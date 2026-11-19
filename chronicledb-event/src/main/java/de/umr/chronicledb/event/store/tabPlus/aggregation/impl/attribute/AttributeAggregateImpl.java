package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Base interface for {@link Aggregate aggregates} defined on a single 
 * attribute.
 */
public interface AttributeAggregateImpl<IN, MERGE,OUT> extends Aggregate<IN, MERGE, OUT> {
	/**
	 * @return The serializer for partial aggregate values.
	 */
	FixedSizeSerializer<MERGE> getSerializer();
}
