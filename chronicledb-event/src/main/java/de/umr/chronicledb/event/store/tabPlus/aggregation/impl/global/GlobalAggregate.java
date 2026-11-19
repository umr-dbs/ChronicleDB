package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;

/**
 * Base class for all global aggregate specifications. Those are aggregates that
 * do not depend on a single attributes (e.g., the total event count).
 * Sub-classes may be added to a {@link TABPlusEventStore} configuration in order to
 * store them as small materialized aggregates. Every sub-class needs to be
 * accompanied by a corresponding {@link GlobalAggregateProvider} instance.
 */
public abstract class GlobalAggregate extends EventAggregate {

	/**
	 * Creates a new GlobalAggregate instance
	 * 
	 * @param aggregateId The unique aggregate id.
	 */
	protected GlobalAggregate(String aggregateId) {
		super(aggregateId);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected String getInstanceId() {
		return ":" + getAggregateId();
	}

}
