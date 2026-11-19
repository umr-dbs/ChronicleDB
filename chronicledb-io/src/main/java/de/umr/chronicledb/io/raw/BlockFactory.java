package de.umr.chronicledb.io.raw;

import java.nio.ByteBuffer;

/**
 * Factory for {@link Block blocks}.
 */
public interface BlockFactory {

	/**
	 * Creates a new, empty block with the given size.
	 * 
	 * @param blockSize
	 *            The size of the new block.
	 * @return the newly created block
	 */
	Block create(int blockSize);

	/**
	 * Creates a block from the given byte buffer. The resulting block may take
	 * ownership of the byte buffer.
	 * 
	 * @param buffer
	 *            The byte of the underlying block
	 * @return the newly created block
	 */
	Block fromBytes(ByteBuffer buffer);

}
