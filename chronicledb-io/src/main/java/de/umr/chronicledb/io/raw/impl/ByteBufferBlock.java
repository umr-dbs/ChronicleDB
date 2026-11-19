package de.umr.chronicledb.io.raw.impl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import de.umr.chronicledb.io.raw.Block;

/**
 * An implementation of the {@link Block} interface backed by a
 * {@link ByteBuffer}.
 */
public final class ByteBufferBlock implements Block {

	/** The block data */
	private final ByteBuffer buffer;

	/**
	 * Create a new instance from the given data. Thereby the given byteOrder and
	 * buffer type are enforced by copying the given buffer if necessary.
	 * However, if a copy is not necessary the block takes ownership of the
	 * given buffer.
	 * 
	 * @param buffer
	 *            The block data.
	 * @param byteOrder
	 *            The desired byte order.
	 * @param direct
	 *            Indicator whether to use a direct or head byte buffer.
	 * @return The newly created block.
	 */
	public static ByteBufferBlock from(ByteBuffer buffer, ByteOrder byteOrder, boolean direct) {
		if ( !buffer.hasRemaining() )
			throw new IllegalArgumentException("No bytes left in the given buffer.");
		if ( direct == buffer.isDirect() )
			return new ByteBufferBlock(buffer.slice().order(byteOrder));
		else {
			ByteBuffer target =
				direct ? ByteBuffer.allocateDirect(buffer.remaining()) : ByteBuffer.allocate(buffer.remaining());
			int pos = buffer.position();
			target.put(buffer);
			buffer.position(pos);
			return new ByteBufferBlock(target.rewind().order(byteOrder));
		}
	}

	/**
	 * Creates a new ByteBufferBlock instance from the given specs.
	 * 
	 * @param blockSize
	 *            The desired block size.
	 * @param byteOrder
	 *            The desired byte order size.
	 * @param direct
	 *            Indicator whether to create a direct or heap byte buffer.
	 */
	public ByteBufferBlock(int blockSize, ByteOrder byteOrder, boolean direct) {
		if ( blockSize <= 0 )
			throw new IllegalArgumentException(String.format("Illegal block size: %d.", blockSize));
		this.buffer = direct ? ByteBuffer.allocateDirect(blockSize).order(byteOrder) : ByteBuffer.allocate(blockSize)
			.order(byteOrder);
	}

	/**
	 * Internal. Used by {@link #from(ByteBuffer, ByteOrder, boolean)}
	 * 
	 * @param buffer
	 *            The read-to-use buffer.
	 */
	private ByteBufferBlock(ByteBuffer buffer) {
		this.buffer = buffer;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSize() {
		return buffer.remaining();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ByteBuffer getBytes() {
		return buffer.duplicate().order(buffer.order());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("ByteBufferBlock [capacity=%d, available=%d, direct=%b, endianess=%s]", buffer.capacity(),
			buffer.remaining(), buffer.isDirect(), buffer.order());
	}

}
