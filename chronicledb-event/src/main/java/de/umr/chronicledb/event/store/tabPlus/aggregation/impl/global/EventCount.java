package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

/**
 * Counts the number of events.
 */
public class EventCount extends GlobalAggregate {

	/**
	 * Creates a new EventCount instance
	 */
	public EventCount() {
		super(EventCountProvider.ID);
	}

}
