package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBoxSerializer;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;


/**
 * Provider implementation for the attribute bounding box aggregate (see
 * {@link AttributeBoundingBox}).
 */
@MetaInfServices
public class AttributeBoundingBoxProvider implements AttributeAggregateProvider {
	
	public static final String ID = "BBOX";

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String aggregateId() {
		return ID;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public AttributeAggregateImpl<Geometry, BoundingBox, BoundingBox> create(Attribute attribute) {
		if ( attribute.getType() != DataType.GEOMETRY )
			throw new IllegalArgumentException(String.format("BoundingBox not supported on attributes of type: %s (%s)",
					attribute.getType(), attribute));
		return new BoundingBoxAggregate(getInstanceId(attribute));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public AttributeAggregate newInstance(String attribute) {
		return new AttributeBoundingBox(attribute);
	}
	
	public static final class BoundingBoxAggregate extends AbstractAttributeAggregateImpl<Geometry, BoundingBox, BoundingBox> {

		/**
		 * Creates a new BoundBoxAggregate instance
		 * @param id The aggregate function's unique id.
		 */
		protected BoundingBoxAggregate(String id) {
			super(id, BoundingBoxSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public BoundingBox lift(Geometry in) {
			return BoundingBox.fromGeometry(in);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public BoundingBox merge(BoundingBox left, BoundingBox right) {
			if ( Double.isNaN(left.getMinX()) )
				return right;
			else if ( Double.isNaN(right.getMinX()) )
				return left;
			else {
				return new BoundingBox(
					Math.min(left.getMinX(), right.getMinX()),
					Math.min(left.getMinY(), right.getMinY()),
					Math.max(left.getMaxX(), right.getMaxX()),
					Math.max(left.getMaxY(), right.getMaxY())
				);
			}
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public BoundingBox lower(BoundingBox in) {
			return in;
		}
		
	}

}
