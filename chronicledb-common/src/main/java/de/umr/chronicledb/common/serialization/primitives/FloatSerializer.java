package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Float}.
 */
public class FloatSerializer implements FixedSizeSerializer<Float> {

	/** The singleton instance of this serializer */
	public static final FloatSerializer INSTANCE = new FloatSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Float value, ByteBuffer target) throws BufferOverflowException {
		target.putFloat(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Float deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.getFloat();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Float.BYTES;
	}

}
