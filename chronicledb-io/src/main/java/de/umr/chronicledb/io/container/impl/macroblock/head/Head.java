package de.umr.chronicledb.io.container.impl.macroblock.head;

import java.io.IOException;

import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.raw.Block;

/**
 * This interface represents the head of an {@link AbstractMacroBlockContainer}.
 * That is, it manages the most recent {@link MacroBlock}, and thus append
 * operations.
 */
public interface Head {

	/**
	 * Adds the given block to the head of the underlying
	 * {@link AbstractMacroBlockContainer}. The block may be split among several
	 * {@link MacroBlock MacroBlocks}
	 * 
	 * @param id
	 *            The id of the new block to append.
	 * @param block
	 *            The block to append.
	 * @return The id of the {@link MacroBlock}, that contains the (first
	 *         portion of the) entry.
	 * @throws IOException
	 *             On any IO error adding the block.
	 */
	long add(long id, Block block) throws IOException;

	/**
	 * Closes the head and releases all corresponding resources.
	 */
	void close();
}