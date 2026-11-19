package de.umr.chronicledb.io.concurrent.container.decorators;

import java.nio.ByteOrder;

import de.umr.chronicledb.io.container.decorators.base.AbstractLZ4CompressionContainerTest;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.util.TestContainer;

/**
 * 
 */
public class ConcurrentLZ4CompressionContainerTest extends AbstractLZ4CompressionContainerTest {

	/**
	 * Creates a new ConcurrentLZ4CompressionContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public ConcurrentLZ4CompressionContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentLZ4CompressionContainer createContainer(TestContainer underlying, int blockSize,
		BlockFactory factory) {
		return new ConcurrentLZ4CompressionContainer(underlying, blockSize, factory);
	}

}
