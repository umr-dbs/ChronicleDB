package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

/**
 * Counts the non-null values over the given attribute.
 */
public class AttributeCount extends AttributeAggregate {

	/**
	 * Creates a new AttributeCount instance
	 * 
	 * @param attribute
	 *            The attribute to apply the aggregate to.
	 */
	public AttributeCount(String attribute) {
		super(attribute, AttributeCountProvider.ID);
	}

}
