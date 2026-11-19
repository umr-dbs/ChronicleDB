package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Long}.
 */
public class LongSerializer implements FixedSizeSerializer<Long> {

	/** The singleton instance of this serializer */
	public static final LongSerializer INSTANCE = new LongSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Long value, ByteBuffer target) throws BufferOverflowException {
		target.putLong(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Long deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.getLong();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Long.BYTES;
	}

}
