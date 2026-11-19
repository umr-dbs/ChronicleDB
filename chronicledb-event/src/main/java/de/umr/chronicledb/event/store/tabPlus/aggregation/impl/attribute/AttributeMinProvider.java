package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import de.umr.chronicledb.common.serialization.primitives.*;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import org.kohsuke.MetaInfServices;

/**
 * Provider implementation for the attribute min aggregate (see
 * {@link AttributeMin}).
 */
@MetaInfServices
public class AttributeMinProvider implements AttributeAggregateProvider {

	public static final String ID = "MIN";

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
				return new ByteMin(getInstanceId(attribute));
			}
			case SHORT: {
				return new ShortMin(getInstanceId(attribute));
			}
			case INTEGER: {
				return new IntMin(getInstanceId(attribute));
			}
			case LONG: {
				return new LongMin(getInstanceId(attribute));
			}
			case FLOAT: {
				return new FloatMin(getInstanceId(attribute));
			}
			case DOUBLE: {
				return new DoubleMin(getInstanceId(attribute));
			}
			default: {
				throw new IllegalArgumentException(String.format("Minimum not supported on attributes of type: %s (%s)",
					attribute.getType(), attribute));
			}
		}
	}
	
	// Note those implementations are here for performance reasons. Somehow, a generic
	// implementation is slower than specialized ones.
	
	/**
	 * Minimum implementation for {@link DataType#BYTE byte} attributes 
	 */
	private static final class ByteMin extends AbstractAttributeAggregateImpl<Byte, Byte, Byte> {
		
		/**
		 * Creates a new ByteMin instance
		 * @param id The aggregate function's unique id
		 */
		protected ByteMin(String id) {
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
			return left <= right ? left : right;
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
	 * Minimum implementation for {@link DataType#SHORT short} attributes 
	 */
	private static final class ShortMin extends AbstractAttributeAggregateImpl<Short, Short, Short> {
		
		/**
		 * Creates a new ShortMin instance
		 * @param id The aggregate function's unique id
		 */
		protected ShortMin(String id) {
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
			return left <= right ? left : right;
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
	 * Minimum implementation for {@link DataType#INTEGER integer} attributes 
	 */
	private static final class IntMin extends AbstractAttributeAggregateImpl<Integer, Integer, Integer> {
		
		/**
		 * Creates a new IntMin instance
		 * @param id The aggregate function's unique id
		 */
		private IntMin(String id) {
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
			return left <= right ? left : right;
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
	 * Minimum implementation for {@link DataType#LONG long} attributes 
	 */
	private static final class LongMin extends AbstractAttributeAggregateImpl<Long, Long, Long> {
		
		/**
		 * Creates a new LongMin instance
		 * @param id The aggregate function's unique id
		 */
		protected LongMin(String id) {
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
			return left <= right ? left : right;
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
	 * Minimum implementation for {@link DataType#FLOAT float} attributes 
	 */
	private static final class FloatMin extends AbstractAttributeAggregateImpl<Float, Float, Float> {
		
		/**
		 * Creates a new FloatMin instance
		 * @param id The aggregate function's unique id
		 */
		private FloatMin(String id) {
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
			return left <= right ? left : right;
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
	 * Minimum implementation for {@link DataType#DOUBLE double} attributes 
	 */
	private static final class DoubleMin extends AbstractAttributeAggregateImpl<Double, Double, Double> {

		/**
		 * Creates a new DoubleMin instance
		 * @param id The aggregate function's unique id
		 */
		private DoubleMin(String id) {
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
			return left <= right ? left : right;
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
		return new AttributeMin(attribute);
	}
}
