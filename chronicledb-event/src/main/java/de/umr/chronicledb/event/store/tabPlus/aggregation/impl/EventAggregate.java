package de.umr.chronicledb.event.store.tabPlus.aggregation.impl;

import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;

import java.util.Objects;

/**
 * Base class for all aggregate specifications. Sub-classes may be added to a
 * {@link TABPlusEventStore} in order to store them as small materialized
 * aggregates.
 */
public abstract class EventAggregate {

	/** The unique id of the aggregate (e.g. "COUNT"). */
	private final String aggregateId;

	/**
	 * Creates a new EventAggregate instance
	 * @param aggregateId
	 * 				A unique id for this aggregate.
	 */
	protected EventAggregate(String aggregateId) {
		this.aggregateId = aggregateId.toUpperCase();
	}

	/**
	 * @return the The unique id of this aggreagte (e.g., "COUNT").
	 */
	public final String getAggregateId() {
		return this.aggregateId;
	}

	/**
	 * @return A unique id for this aggregate instance (e.g., "ATTRIBUTE:COUNT")
	 */
	protected abstract String getInstanceId();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return getInstanceId();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int hashCode() {
		return Objects.hash(getInstanceId());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( !(obj instanceof EventAggregate) )
			return false;
		EventAggregate other = (EventAggregate) obj;
		return Objects.equals(getInstanceId(), other.getInstanceId());
	}
}
