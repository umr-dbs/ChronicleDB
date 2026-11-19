package de.umr.chronicledb.io.concurrent.container.decorators;

import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.container.decorators.base.AbstractLZ4CompressionContainer;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Applies LZ4 compression to blocks before passing them to an underlying
 * container instance.
 * <p>
 * This implementation may be used with {@link ConcurrentContainer}
 * implementations.
 */
public final class ConcurrentLZ4CompressionContainer extends AbstractLZ4CompressionContainer implements ConcurrentContainer {

	/**
	 * Creates a new ConcurrentLZ4CompressionContainer instance
	 * 
	 * @param container
	 *            The underlying container.
	 * @param blockSize
	 *            The block size.
	 * @param bf
	 *            The block factory.
	 */
	public <T extends ConcurrentContainer & VariableBlockSize> ConcurrentLZ4CompressionContainer(T container,
		int blockSize, BlockFactory bf) {
		super(container, blockSize, bf);
	}

}
