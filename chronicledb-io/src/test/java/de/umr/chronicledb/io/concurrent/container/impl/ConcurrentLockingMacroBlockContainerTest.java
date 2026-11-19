package de.umr.chronicledb.io.concurrent.container.impl;

import java.io.IOException;
import java.nio.ByteOrder;

import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainerTest;
import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer.AddressTranslationType;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * 
 */
public class ConcurrentLockingMacroBlockContainerTest extends AbstractMacroBlockContainerTest {

	/**
	 * Creates a new ConcurrentLockingMacroBlockContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 * @param copyOnGet Flag to indicate whether to copy the bytes out of a macro-block or return a reference to it on get operations.
	 */
	public ConcurrentLockingMacroBlockContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order,
		boolean copyOnGet, AddressTranslationType att) {
		super(directIO, directByteBuffer, order, copyOnGet, att);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentLockingMacroBlockContainer createContainer(boolean directIO, BlockFactory factory, float spare,
		AddressTranslationType att) throws IOException {
		return new ConcurrentLockingMacroBlockContainer(dir, name, macroBlockSize, directIO, mbBufferSize,
			translationBufferSize, spare, copyOnGet, factory, att);
	}

}
