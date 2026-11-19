package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;

/**
 * Base class for all attribute aggregate specifications. Those are aggregates
 * that are computed over single attributes (e.g., MAX(VALUE)). Sub-classes may
 * be added to a {@link TABPlusEventStore} configuration in order to store them as small
 * materialized aggregates. Every sub-class needs to be accompanied by a
 * corresponding {@link AttributeAggregateProvider} instance.
 */
public abstract class AttributeAggregate extends EventAggregate {

	/** The name of the attribute this aggregate is computed on. */
	private final String attribute;

	/**
	 * Creates a new AttributeAggregate instance
	 * 
	 * @param attribute
	 *            The name of the attribute this aggregate is computed on.
	 * @param aggregateId
	 *            The unique aggregate id (e.g. "COUNT").
	 */
	protected AttributeAggregate(String attribute, String aggregateId) {
		super(aggregateId);
		this.attribute = attribute.toUpperCase();
	}

	/**
	 * @return The name of the attribute this aggregate is computed on.
	 */
	public String getAttribute() {
		return this.attribute;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected final String getInstanceId() {
		return attribute + ":" + getAggregateId();
	}

}
