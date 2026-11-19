package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.event.schema.Attribute.DataType;

/**
 * 
 */
public class AttributeCountTest extends AttributeAggregateTest {

	/**
	 * Creates a new AttributeCountTest instance
	 * 
	 * @param dt
	 */
	public AttributeCountTest(DataType dt) {
		super(dt);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected AttributeAggregate getAggregateInstance(String attribute) {
		return new AttributeCount(attribute);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected boolean supportsType(DataType type) {
		return true;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected Object expectedMergeResult(DataType dt, Object v1, Object v2) {
		return ((Long) v1) + ((Long) v2);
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
		return Long.valueOf(1);
	}

}
