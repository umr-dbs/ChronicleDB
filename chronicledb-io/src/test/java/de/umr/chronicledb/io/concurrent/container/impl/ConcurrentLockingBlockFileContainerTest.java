package de.umr.chronicledb.io.concurrent.container.impl;

import java.io.IOException;
import java.nio.ByteOrder;

import de.umr.chronicledb.io.container.impl.BlockFileContainerTest;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * 
 */
public class ConcurrentLockingBlockFileContainerTest extends BlockFileContainerTest {

	/**
	 * Creates a new ConcurrentBlockFileContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public ConcurrentLockingBlockFileContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentLockingBlockFileContainer createContainer(boolean directIO, int blockSize,
		BlockFactory factory) throws IOException {
		return new ConcurrentLockingBlockFileContainer(dir, name, blockSize, directIO, factory);
	}

}
