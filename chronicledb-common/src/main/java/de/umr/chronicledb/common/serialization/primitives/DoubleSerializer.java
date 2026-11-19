package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Double}.
 */
public class DoubleSerializer implements FixedSizeSerializer<Double> {

	/** The singleton instance of this serializer */
	public static final DoubleSerializer INSTANCE = new DoubleSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Double value, ByteBuffer target) throws BufferOverflowException {
		target.putDouble(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Double deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.getDouble();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Double.BYTES;
	}

}
