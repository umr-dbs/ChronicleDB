package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.serialization.primitives.DoubleSerializer;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import org.kohsuke.MetaInfServices;

/**
 * Provider implementation for the attribute sum aggregate (see
 * {@link AttributeSum}).
 */
@MetaInfServices
public class AttributeSumProvider implements AttributeAggregateProvider {

	public static final String ID = "SUM";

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
	public AttributeAggregateImpl<? extends Number,? extends Number,? extends Number> create(Attribute attribute) {
		switch (attribute.getType()) {
			case BYTE: {
				return new ByteSum(getInstanceId(attribute));
			}
			case SHORT: {
				return new ShortSum(getInstanceId(attribute));
			}
			case INTEGER: {
				return new IntegerSum(getInstanceId(attribute));
			}
			case LONG: {
				return new LongSum(getInstanceId(attribute));
			}
			case FLOAT: {
				return new FloatSum(getInstanceId(attribute));
			}
			case DOUBLE: {
				return new DoubleSum(getInstanceId(attribute));
			}
			default: {
				throw new IllegalArgumentException(
					String.format("Sum not supported on attributes of type: %s (%s)", attribute.getType(), attribute));
			}
		}
	}
	
	// Note those implementations are here for performance reasons. Somehow, a generic
	// implementation is slower than specialized ones.
	
	/**
	 * Sum implementation for {@link DataType#BYTE byte} attributes 
	 */
	private static final class ByteSum extends AbstractAttributeAggregateImpl<Byte, Long, Long> {

		/**
		 * Creates a new ByteSum instance
		 * @param id The aggregate function's unique id
		 */
		public ByteSum(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Byte in) {
			return in.longValue();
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
	 * Sum implementation for {@link DataType#SHORT short} attributes 
	 */
	private static final class ShortSum extends AbstractAttributeAggregateImpl<Short, Long, Long> {

		/**
		 * Creates a new ShortSum instance
		 * @param id The aggregate function's unique id
		 */
		public ShortSum(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Short in) {
			return in.longValue();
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
	 * Sum implementation for {@link DataType#INTEGER integer} attributes 
	 */
	private static final class IntegerSum extends AbstractAttributeAggregateImpl<Integer, Long, Long> {
		/**
		 * Creates a new IntegerSum instance
		 * @param id The aggregate function's unique id
		 */
		public IntegerSum(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Integer in) {
			return in.longValue();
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
	 * Sum implementation for {@link DataType#LONG long} attributes 
	 */
	private static final class LongSum extends AbstractAttributeAggregateImpl<Long, Long, Long> {
		
		/**
		 * Creates a new LongSum instance
		 * @param id The aggregate function's unique id
		 */
		public LongSum(String id) {
			super(id,LongSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(Long in) {
			return in;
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
	 * Sum implementation for {@link DataType#FLOAT float} attributes 
	 */
	private static final class FloatSum extends AbstractAttributeAggregateImpl<Float, Double, Double> {
		
		/**
		 * Creates a new FloatSum instance
		 * @param id The aggregate function's unique id
		 */
		public FloatSum(String id) {
			super(id,DoubleSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double lift(Float in) {
			return in.doubleValue();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double merge(Double left, Double right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double lower(Double in) {
			return in;
		}
	}
	
	/**
	 * Sum implementation for {@link DataType#DOUBLE double} attributes 
	 */
	private static final class DoubleSum extends AbstractAttributeAggregateImpl<Double, Double, Double> {
		
		/**
		 * Creates a new DoubleSum instance
		 * @param id The aggregate function's unique id
		 */
		public DoubleSum(String id) {
			super(id,DoubleSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double lift(Double in) {
			return in;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double merge(Double left, Double right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Double lower(Double in) {
			return in;
		}
	}
	
	/**
	 * {@inheritDoc}
	 */
	@Override
	public AttributeAggregate newInstance(String attribute) {
		return new AttributeSum(attribute);
	}
}
