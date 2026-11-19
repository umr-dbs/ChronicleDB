package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Base class for aggregates defined on a single attribute.
 */
public abstract class AbstractAttributeAggregateImpl<IN, MERGE, OUT> implements AttributeAggregateImpl<IN, MERGE, OUT> {

	/** The unique id of the aggregate */
	private final String id;
	
	/** The serializer */
	private final FixedSizeSerializer<MERGE> serializer;
	
	/**
	 * Creates a new AbstractAttributeAggregate instance
	 * @param id The aggregate function's unique id (see {@link AttributeAggregateProvider#aggregateId()})
	 * @param serializer The serializer to use.
	 */
	protected AbstractAttributeAggregateImpl(String id, FixedSizeSerializer<MERGE> serializer) {
		this.id = id;
		this.serializer = serializer;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final String getId() {
		return id;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final FixedSizeSerializer<MERGE> getSerializer() {
		return serializer;
	}
}
