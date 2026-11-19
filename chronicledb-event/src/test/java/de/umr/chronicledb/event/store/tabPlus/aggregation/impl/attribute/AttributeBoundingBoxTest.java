package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import org.locationtech.jts.geom.Point;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.event.schema.Attribute.DataType;

/**
 * 
 */
public class AttributeBoundingBoxTest extends AttributeAggregateTest {

	/**
	 * Creates a new BoundingBoxAggregateText instance
	 * @param dt
	 */
	public AttributeBoundingBoxTest(DataType dt) {
		super(dt);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected AttributeAggregate getAggregateInstance(String attribute) {
		return new AttributeBoundingBox(attribute);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected boolean supportsType(DataType type) {
		return type == DataType.GEOMETRY;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected BoundingBox expectedLiftResult(DataType dt, Object v) {
		Point p = (Point) v;
		return new BoundingBox(p.getCoordinate().x, p.getCoordinate().y,p.getCoordinate().x, p.getCoordinate().y);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected Object expectedMergeResult(DataType dt, Object v1, Object v2) {
		BoundingBox b1 = (BoundingBox) v1;
		BoundingBox b2 = (BoundingBox) v2;
		
		return new BoundingBox(
				Math.min(b1.getMinX(), b2.getMinX()),
				Math.min(b1.getMinY(), b2.getMinY()),
				Math.max(b1.getMaxX(), b2.getMaxX()),
				Math.max(b1.getMaxY(), b2.getMaxY())
		);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected BoundingBox expectedLowerResult(DataType dt, Object v) {
		return (BoundingBox) v;
	}

}
