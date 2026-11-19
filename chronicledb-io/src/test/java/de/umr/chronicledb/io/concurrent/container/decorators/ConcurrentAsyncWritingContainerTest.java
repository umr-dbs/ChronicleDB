package de.umr.chronicledb.io.concurrent.container.decorators;

import java.nio.ByteOrder;

import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.decorators.base.AbstractAsyncWritingContainer;
import de.umr.chronicledb.io.container.decorators.base.AbstractAsyncWritingContainerTest;


/**
 * 
 */
public class ConcurrentAsyncWritingContainerTest extends AbstractAsyncWritingContainerTest {

	/**
	 * Creates a new ConcurrentAsyncWritingContainerTest instance
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public ConcurrentAsyncWritingContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected AbstractAsyncWritingContainer createContainer(ConcurrentContainer underlying) {
		return new ConcurrentAsyncWritingContainer(underlying);
	}

}
