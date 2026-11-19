package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.Constants;

/**
 * Serializer implementation for {@link String}.
 */
public class StringSerializer implements Serializer<String> {

	/** The singleton instance of this serializer */
	public static final StringSerializer				INSTANCE	= new StringSerializer();

	/** The singleton overflow exception - to prevent expensive construction */
	private static final BufferOverflowException		OVERFLOW	= new BufferOverflowException();

	/** The singleton underflow exception - to prevent expensive construction */
	private static final BufferUnderflowException 		UNDERFLOW 	= new BufferUnderflowException();

	/** The used charset */
	private static final Charset						CHARSET		= StandardCharsets.UTF_8;

	/** The used encoder instance - one per thread */
	private static final ThreadLocal<CharsetEncoder>	TL_ENCODERS	= ThreadLocal.withInitial(() -> CHARSET.newEncoder()
		.onMalformedInput(
			CodingErrorAction.REPORT)
		.onUnmappableCharacter(
			CodingErrorAction.REPORT));

	/** The used decoder instance - one per thread */
	private static final ThreadLocal<CharsetDecoder>	TL_DECODERS	= ThreadLocal.withInitial(() -> CHARSET.newDecoder()
		.onMalformedInput(
			CodingErrorAction.REPORT)
		.onUnmappableCharacter(
			CodingErrorAction.REPORT));

	/** The used temporary charbuffer instance - one per thread */
	private static final ThreadLocal<CharBuffer> 		TL_CHARBUFF = ThreadLocal.withInitial(() -> CharBuffer.allocate(10));

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(String value, ByteBuffer target) throws BufferOverflowException {
		if ( target.remaining() < Short.BYTES + value.length() )
			throw OVERFLOW;
		else if ( value.length() > Constants.USHORT_MAX_VALUE ) {
			throw new IllegalArgumentException(
				String.format("Given string exceeds maximum length of %d.", Constants.USHORT_MAX_VALUE));
		}

		final int startPos = target.position();
		CoderResult res;

		target.position(startPos + Short.BYTES);
		final CharsetEncoder encoder = TL_ENCODERS.get();
		final int length = value.length();

		CharBuffer charbuffer = TL_CHARBUFF.get().clear();
		if (length > charbuffer.capacity()) TL_CHARBUFF.set(charbuffer = CharBuffer.allocate(length));
		charbuffer.put(value);
		charbuffer.flip();

		if ( (res = encoder.reset().encode(charbuffer, target, true)).isUnderflow() )
			res = encoder.flush(target);

		if ( res.isUnderflow() ) {
			int len = target.position() - startPos - Short.BYTES;
			if ( len > Constants.USHORT_MAX_VALUE ) {
				target.position(startPos);
				throw new IllegalArgumentException(
					String.format("Serialized string exceeds maximum length of %d.", Constants.USHORT_MAX_VALUE));
			}
			target.putShort(startPos, (short) len);
		}
		else if ( res.isOverflow() ) {
			throw OVERFLOW;
		}
		else if ( res.isMalformed() ) {
			throw new RuntimeException("Unable to serialize String.", new MalformedInputException(value.length()));
		}
		else {
			throw new RuntimeException("Unable to serialize String.", new UnmappableCharacterException(value.length()));
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String deserialize(ByteBuffer src) throws BufferUnderflowException {
		final int oldLimit = src.limit();
		final int oldPosition = src.position();

		final int len = Short.toUnsignedInt(src.getShort());
		if ( src.remaining() < len ) {
			src.position(oldPosition);
			throw UNDERFLOW;
		}

		CharBuffer charbuffer = TL_CHARBUFF.get().clear();
		if (charbuffer.capacity() < len) {
			TL_CHARBUFF.set(charbuffer = CharBuffer.allocate(len));
		}
		CoderResult res;
		try {
			final CharsetDecoder decoder = TL_DECODERS.get();
			if ( (res = decoder.reset().decode(src.limit(src.position() + len), charbuffer, true)).isUnderflow() )
				res = decoder.flush(charbuffer);

			if ( res.isUnderflow() ) {
				return charbuffer.flip().toString();
			}
			else if ( res.isMalformed() ) {
				throw new RuntimeException("Unable to deserialize String.", new MalformedInputException(len));
			}
			else {
				throw new RuntimeException("Unable to deserialize String.", new UnmappableCharacterException(len));
			}
		}
		finally {
			// Restore limit
			src.limit(oldLimit);
		}
	}
}
