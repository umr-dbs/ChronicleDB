package de.umr.chronicledb.common.serialization;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

/**
 * (De-)Serializes a given value to/from a {@link ByteBuffer}.
 * 
 * @param <T>
 *            The value type.
 */
public interface Serializer<T> {

	/**
	 * Serializes the given value into the given buffer.
	 * 
	 * @param value
	 *            The value to serialize.
	 * @param target
	 *            The target buffer.
	 * @throws BufferOverflowException
	 *             If the given buffer's capacity is not sufficient to hold the
	 *             serialized value.
	 */
	void serialize(T value, ByteBuffer target) throws BufferOverflowException;

	/**
	 * Deserializes a value of type T from the given buffer.
	 * 
	 * @param src
	 *            The buffer holding the binary representation of the given
	 *            value.
	 * @return The deserialized value.
	 * @throws BufferUnderflowException
	 *             If the given src buffer does no provide sufficient bytes.
	 */
	T deserialize(ByteBuffer src) throws BufferUnderflowException;

}
