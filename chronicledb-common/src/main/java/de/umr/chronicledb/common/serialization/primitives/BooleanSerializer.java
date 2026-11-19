package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Boolean}.
 */
public class BooleanSerializer implements FixedSizeSerializer<Boolean> {

	/** The singleton instance of this serializer */
	public static final BooleanSerializer INSTANCE = new BooleanSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Boolean value, ByteBuffer target) throws BufferOverflowException {
		target.put(value ? (byte) 1 : (byte) 0);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Boolean deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.get() != 0;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Byte.BYTES;
	}

}
