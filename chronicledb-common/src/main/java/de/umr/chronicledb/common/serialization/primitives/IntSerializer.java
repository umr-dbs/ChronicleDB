package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Integer}.
 */
public class IntSerializer implements FixedSizeSerializer<Integer> {

	/** The singleton instance of this serializer */
	public static final IntSerializer INSTANCE = new IntSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Integer value, ByteBuffer target) throws BufferOverflowException {
		target.putInt(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Integer deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.getInt();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Integer.BYTES;
	}

}
