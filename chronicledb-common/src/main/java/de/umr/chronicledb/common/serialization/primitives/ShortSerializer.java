package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

/**
 * Serializer implementation for {@link Short}.
 */
public class ShortSerializer implements FixedSizeSerializer<Short> {

	/** The singleton instance of this serializer */
	public static final ShortSerializer INSTANCE = new ShortSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Short value, ByteBuffer target) throws BufferOverflowException {
		target.putShort(value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Short deserialize(ByteBuffer src) throws BufferUnderflowException {
		return src.getShort();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return Short.BYTES;
	}

}
