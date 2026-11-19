package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

/**
 * Provider implementation for the attribute count aggregate (see
 * {@link AttributeCount}).
 */
@MetaInfServices
public class AttributeCountProvider implements AttributeAggregateProvider {

	public static final String ID = "COUNT";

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
	public AttributeAggregateImpl<?, Long, Long> create(Attribute attribute) {

		switch (attribute.getType()) {
			case BOOLEAN: {
				return new BooleanCount(getInstanceId(attribute));
			}
			case BYTE: {
				return new ByteCount(getInstanceId(attribute));
			}
			case SHORT: {
				return new ShortCount(getInstanceId(attribute));
			}
			case INTEGER: {
				return new IntegerCount(getInstanceId(attribute));
			}
			case LONG: {
				return new LongCount(getInstanceId(attribute));
			}
			case FLOAT: {
				return new FloatCount(getInstanceId(attribute));
			}
			case DOUBLE: {
				return new DoubleCount(getInstanceId(attribute));
			}
			case STRING: {
				return new StringCount(getInstanceId(attribute));
			}
			case GEOMETRY: {
				return new GeometryCount(getInstanceId(attribute));
			}
			default: {
				throw new IllegalArgumentException(
					String.format("Count not supported on attributes of type: %s (%s)", attribute.getType(), attribute));
			}
		}
	}
	
	// Note those implementations are here for performance reasons. Somehow, a generic
	// implementation is slower than specialized ones.
	
	/**
	 * Count implementation for {@link DataType#BYTE byte} attributes 
	 */
	private static final class BooleanCount extends AbstractAttributeAggregateImpl<Boolean, Long, Long> {

		/**
		 * Creates a new ByteCount instance
		 * @param id The unique aggregate id
		 */
		public BooleanCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Boolean in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#BYTE byte} attributes 
	 */
	private static final class ByteCount extends AbstractAttributeAggregateImpl<Byte, Long, Long> {

		/**
		 * Creates a new ByteCount instance
		 * @param id The aggregate function's unique id
		 */
		public ByteCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Byte in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#SHORT short} attributes 
	 */
	private static final class ShortCount extends AbstractAttributeAggregateImpl<Short, Long, Long> {
		
		/**
		 * Creates a new ShortCount instance
		 * @param id The aggregate function's unique id
		 */
		public ShortCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Short in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#INTEGER integer} attributes 
	 */
	private static final class IntegerCount extends AbstractAttributeAggregateImpl<Integer, Long, Long> {
		
		/**
		 * Creates a new IntegerCount instance
		 * @param id The aggregate function's unique id
		 */
		public IntegerCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Integer in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#LONG long} attributes 
	 */
	private static final class LongCount extends AbstractAttributeAggregateImpl<Long, Long, Long> {
		
		/**
		 * Creates a new LongCount instance
		 * @param id The aggregate function's unique id
		 */
		public LongCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Long in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#FLOAT float} attributes 
	 */
	private static final class FloatCount extends AbstractAttributeAggregateImpl<Float, Long, Long> {
		
		/**
		 * Creates a new FloatCount instance
		 * @param id The aggregate function's unique id
		 */
		public FloatCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Float in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#DOUBLE double} attributes 
	 */
	private static final class DoubleCount extends AbstractAttributeAggregateImpl<Double, Long, Long> {
		
		/**
		 * Creates a new DoubleCount instance
		 * @param id The aggregate function's unique id
		 */
		public DoubleCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Double in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#STRING string} attributes 
	 */
	private static final class StringCount extends AbstractAttributeAggregateImpl<String, Long, Long> {
		
		/**
		 * Creates a new StringCount instance
		 * @param id The aggregate function's unique id
		 */
		public StringCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(String in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}
	
	/**
	 * Count implementation for {@link DataType#GEOMETRY geometry} attributes 
	 */
	private static final class GeometryCount extends AbstractAttributeAggregateImpl<Geometry, Long, Long> {
		
		/**
		 * Creates a new GeometryCount instance
		 * @param id The aggregate function's unique id
		 */
		public GeometryCount(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Geometry in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public AttributeAggregate newInstance(String attribute) {
		return new AttributeCount(attribute);
	}
}
