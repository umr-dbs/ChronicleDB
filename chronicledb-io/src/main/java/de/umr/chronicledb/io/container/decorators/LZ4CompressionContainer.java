package de.umr.chronicledb.io.container.decorators;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.container.decorators.base.AbstractLZ4CompressionContainer;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Applies LZ4 compression to blocks before passing them to an underlying
 * container instance.
 */
public final class LZ4CompressionContainer extends AbstractLZ4CompressionContainer {

	/**
	 * Creates a new LZ4CompressionContainer instance
	 * 
	 * @param container
	 *            The underlying container.
	 * @param blockSize
	 *            The block size.
	 * @param bf
	 *            The block factory.
	 */
	public <T extends Container & VariableBlockSize> LZ4CompressionContainer(T container, int blockSize,
		BlockFactory bf) {
		super(container,blockSize,bf);
	}
}
