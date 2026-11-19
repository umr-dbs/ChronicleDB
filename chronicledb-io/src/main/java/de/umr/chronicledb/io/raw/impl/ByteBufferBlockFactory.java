package de.umr.chronicledb.io.raw.impl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Implementation of the {@link BlockFactory} for {@link ByteBufferBlock
 * ByteBufferBlocks}.
 */
public final class ByteBufferBlockFactory implements BlockFactory {

	private final boolean	direct;

	private final ByteOrder	order;

	/**
	 * Creates a new ByteBufferBlockFactory instance from the given spec. All
	 * blocks created by this factory will match these specs.
	 * 
	 * @param direct
	 *            Indicator whether to create a direct or heap byte buffer.
	 * @param order
	 *            The desired byte order size.
	 */
	public ByteBufferBlockFactory(boolean direct, ByteOrder order) {
		this.direct = direct;
		this.order = order;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ByteBufferBlock create(int blockSize) {
		return new ByteBufferBlock(blockSize, order, direct);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ByteBufferBlock fromBytes(ByteBuffer buffer) {
		return ByteBufferBlock.from(buffer, order, direct);
	}

}
