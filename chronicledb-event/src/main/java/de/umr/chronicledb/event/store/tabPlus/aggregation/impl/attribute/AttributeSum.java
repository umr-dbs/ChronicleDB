package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

/**
 * Computes the sum over the specified attribute.
 */
public class AttributeSum extends AttributeAggregate {

	/**
	 * Creates a new AttributeSum instance
	 * 
	 * @param attribute
	 *            The attribute to apply the aggregate to.
	 */
	public AttributeSum(String attribute) {
		super(attribute, AttributeSumProvider.ID);
	}

}
