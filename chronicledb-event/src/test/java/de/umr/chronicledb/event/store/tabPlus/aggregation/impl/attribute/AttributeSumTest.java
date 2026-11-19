package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.event.schema.Attribute.DataType;

/**
 * 
 */
public class AttributeSumTest extends AttributeAggregateTest {

	/**
	 * Creates a new AttributeCountTest instance
	 * 
	 * @param dt
	 */
	public AttributeSumTest(DataType dt) {
		super(dt);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected AttributeAggregate getAggregateInstance(String attribute) {
		return new AttributeSum(attribute);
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
	@Override
	protected Object expectedMergeResult(DataType dt, Object v1, Object v2) {
		switch (dt) {
			case BYTE:
			case SHORT:
			case INTEGER:
			case LONG:
				return ((Long) v1) + ((Long) v2);
			case FLOAT:
			case DOUBLE:
				return ((Double) v1) + ((Double) v2);
			default:
				throw new IllegalArgumentException("Merge called for unsupported data-type: " + dt);

		}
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
		switch (dt) {
			case BYTE:
			case SHORT:
			case INTEGER:
			case LONG:
				return ((Number) v).longValue();
			case FLOAT:
			case DOUBLE:
				return ((Number) v).doubleValue();
			default:
				throw new IllegalArgumentException("Lift called for unsupported data-type: " + dt);

		}
	}

}
