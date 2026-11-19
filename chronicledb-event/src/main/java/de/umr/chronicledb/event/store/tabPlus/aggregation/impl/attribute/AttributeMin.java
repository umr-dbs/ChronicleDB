package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

/**
 * Computes the minimum value over the given attribute.
 */
public class AttributeMin extends AttributeAggregate {

	/**
	 * Creates a new AttributeMin instance
	 * 
	 * @param attribute
	 *            The attribute to apply the aggregate to.
	 */
	public AttributeMin(String attribute) {
		super(attribute, AttributeMinProvider.ID);
	}

}
