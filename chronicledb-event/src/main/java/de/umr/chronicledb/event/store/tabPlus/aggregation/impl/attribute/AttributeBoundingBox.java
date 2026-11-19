package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.event.schema.Attribute.DataType;

/**
 * Computes an axis-parallel bounding box over the given
 * {@link DataType#GEOMETRY} attribute.
 */
public class AttributeBoundingBox extends AttributeAggregate {

	/**
	 * Creates a new AttributeBoundingBox instance
	 * 
	 * @param attribute
	 *            The attribute to apply the aggregate to.
	 */
	public AttributeBoundingBox(String attribute) {
		super(attribute, AttributeBoundingBoxProvider.ID);
	}

}
