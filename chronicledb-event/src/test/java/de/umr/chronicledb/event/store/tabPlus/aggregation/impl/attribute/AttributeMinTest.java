package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.event.schema.Attribute.DataType;

/**
 * 
 */
public class AttributeMinTest extends AttributeAggregateTest {

	/**
	 * Creates a new AttributeCountTest instance
	 * 
	 * @param dt
	 */
	public AttributeMinTest(DataType dt) {
		super(dt);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected AttributeAggregate getAggregateInstance(String attribute) {
		return new AttributeMin(attribute);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected boolean supportsType(DataType type) {
		return type.isNumeric();
	}

	/**
	 * @{inheritDoc}
	 */
	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Override
	protected Object expectedMergeResult(DataType dt, Object v1, Object v2) {
		return ((Comparable) v1).compareTo((Comparable) v2) <= 0 ? v1 : v2;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected Object expectedLowerResult(DataType dt, Object v) {
		return v;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected Object expectedLiftResult(DataType dt, Object v) {
		return v;
	}

}
