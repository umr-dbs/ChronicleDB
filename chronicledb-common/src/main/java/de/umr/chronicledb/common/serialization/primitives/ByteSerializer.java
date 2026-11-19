package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Byte}.
 */
public class ByteSerializer implements FixedSizeSerializer<Byte> {

	/** The singleton instance of this serializer */
	public static final ByteSerializer INSTANCE = new ByteSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Byte value, ByteBuffer target) throws BufferOverflowException {
		target.put(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Byte deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Byte.BYTES;
	}

}
