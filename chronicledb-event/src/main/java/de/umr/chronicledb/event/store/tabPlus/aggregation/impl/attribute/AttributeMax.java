package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

/**
 * Computes the maximum value over the given attribute.
 */
public class AttributeMax extends AttributeAggregate {

	/**
	 * Creates a new AttributeMax instance
	 * 
	 * @param attribute
	 *            The attribute to apply the aggregate to.
	 */
	public AttributeMax(String attribute) {
		super(attribute, AttributeMaxProvider.ID);
	}

}
