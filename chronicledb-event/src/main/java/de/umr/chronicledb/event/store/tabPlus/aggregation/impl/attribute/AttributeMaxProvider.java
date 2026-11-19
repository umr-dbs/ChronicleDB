package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.serialization.primitives.*;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import org.kohsuke.MetaInfServices;

/**
 * Provider implementation for the attribute max aggregate (see
 * {@link AttributeMax}).
 */
@MetaInfServices
public class AttributeMaxProvider implements AttributeAggregateProvider {

	public static final String ID = "MAX";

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
	public AttributeAggregateImpl<? extends Comparable<?>,? extends Comparable<?>,? extends Comparable<?>> create(Attribute attribute) {

		switch (attribute.getType()) {
			case BYTE: {
				return new ByteMax(getInstanceId(attribute));
			}
			case SHORT: {
				return new ShortMax(getInstanceId(attribute));
			}
			case INTEGER: {
				return new IntMax(getInstanceId(attribute));
			}
			case LONG: {
				return new LongMax(getInstanceId(attribute));
			}
			case FLOAT: {
				return new FloatMax(getInstanceId(attribute));
			}
			case DOUBLE: {
				return new DoubleMax(getInstanceId(attribute));
			}
			default: {
				throw new IllegalArgumentException(String.format("Maximum not supported on attributes of type: %s (%s)",
					attribute.getType(), attribute));
			}
		}
	}
	
	// Note those implementations are here for performance reasons. Somehow, a generic
	// implementation is slower than specialized ones.
	
	/**
	 * Maximum implementation for {@link DataType#BYTE byte} attributes 
	 */
	private static final class ByteMax extends AbstractAttributeAggregateImpl<Byte, Byte, Byte> {
		
		/**
		 * Creates a new ByteMax instance
		 * @param id The aggregate function's unique id
		 */
		protected ByteMax(String id) {
			super(id, ByteSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Byte lift(Byte in) {
			return in;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Byte merge(Byte left, Byte right) {
			return left >= right ? left : right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Byte lower(Byte in) {
			return in;
		}
	}
	
	/**
	 * Maximum implementation for {@link DataType#SHORT short} attributes 
	 */
	private static final class ShortMax extends AbstractAttributeAggregateImpl<Short, Short, Short> {
		
		/**
		 * Creates a new ShortMax instance
		 * @param id The aggregate function's unique id
		 */
		protected ShortMax(String id) {
			super(id, ShortSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Short lift(Short in) {
			return in;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Short merge(Short left, Short right) {
			return left >= right ? left : right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Short lower(Short in) {
			return in;
		}
	}
	
	/**
	 * Maximum implementation for {@link DataType#INTEGER integer} attributes 
	 */
	private static final class IntMax extends AbstractAttributeAggregateImpl<Integer, Integer, Integer> {
		
		/**
		 * Creates a new IntMax instance
		 * @param id The aggregate function's unique id
		 */
		private IntMax(String id) {
			super(id, IntSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Integer lift(Integer in) {
			return in;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Integer merge(Integer left, Integer right) {
			return left >= right ? left : right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Integer lower(Integer in) {
			return in;
		}
	}
	
	/**
	 * Maximum implementation for {@link DataType#LONG long} attributes 
	 */
	private static final class LongMax extends AbstractAttributeAggregateImpl<Long, Long, Long> {
		
		/**
		 * Creates a new LongMax instance
		 * @param id The aggregate function's unique id
		 */
		protected LongMax(String id) {
			super(id, LongSerializer.INSTANCE);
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
			return left >= right ? left : right;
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
	 * Maximum implementation for {@link DataType#FLOAT float} attributes 
	 */
	private static final class FloatMax extends AbstractAttributeAggregateImpl<Float, Float, Float> {
		
		/**
		 * Creates a new FloatMax instance
		 * @param id The aggregate function's unique id
		 */
		private FloatMax(String id) {
			super(id, FloatSerializer.INSTANCE);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Float lift(Float in) {
			return in;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Float merge(Float left, Float right) {
			return left >= right ? left : right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Float lower(Float in) {
			return in;
		}
	}
	
	/**
	 * Maximum implementation for {@link DataType#DOUBLE double} attributes 
	 */
	private static final class DoubleMax extends AbstractAttributeAggregateImpl<Double, Double, Double> {

		/**
		 * Creates a new DoubleMax instance
		 * @param id The aggregate function's unique id
		 */
		private DoubleMax(String id) {
			super(id, DoubleSerializer.INSTANCE);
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
			return left >= right ? left : right;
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
		return new AttributeMax(attribute);
	}
}
