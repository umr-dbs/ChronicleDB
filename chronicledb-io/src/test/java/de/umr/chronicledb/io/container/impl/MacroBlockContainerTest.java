package de.umr.chronicledb.io.container.impl;

import java.io.IOException;
import java.nio.ByteOrder;

import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer.AddressTranslationType;
import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainerTest;
import de.umr.chronicledb.io.raw.BlockFactory;

public class MacroBlockContainerTest extends AbstractMacroBlockContainerTest {

	/**
	 * Creates a new BlockFileIOTest instance
	 */
	public MacroBlockContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order, boolean copyOnGet,
		AddressTranslationType att) {
		super(directIO, directByteBuffer, order, copyOnGet, att);
	}

	protected MacroBlockContainer createContainer(boolean directIO, BlockFactory factory, float spare,
		AddressTranslationType att) throws IOException {
		return new MacroBlockContainer(dir, name, macroBlockSize, directIO, mbBufferSize, translationBufferSize, spare,
			copyOnGet, factory, att);
	}
}
