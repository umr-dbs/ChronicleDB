package de.umr.chronicledb.io.container.decorators;

import java.nio.ByteOrder;

import de.umr.chronicledb.io.container.decorators.base.AbstractLZ4CompressionContainerTest;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.util.TestContainer;

/**
 * 
 */
public class LZ4CompressionContainerTest extends AbstractLZ4CompressionContainerTest {

	/**
	 * Creates a new LZ4CompressionContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public LZ4CompressionContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	protected LZ4CompressionContainer createContainer(TestContainer underlying, int blockSize, BlockFactory factory) {
		return new LZ4CompressionContainer(underlying, blockSize, factory);
	}
}
