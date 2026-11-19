package de.umr.chronicledb.io.raw;

import java.io.IOException;
import java.nio.ByteBuffer;

import de.umr.chronicledb.io.util.SafeCloseable;

/**
 * Interface for {@link Block} based storage access.
 */
public interface RawBlockIO extends SafeCloseable {

	default void writeBlock(long blockId, Block block) throws IOException {
		writeBlock(blockId, block.getBytes());
	}

	default void readBlock(long blockId, Block data) throws IOException {
		readBlock(blockId, data.getBytes());
	}

	/**
	 * Writes the given data to the given block with the given id. The buffer
	 * must provide exactly blockSize bytes.
	 * 
	 * @param blockId
	 *            The id of the block to write to
	 * @param data
	 *            the data to write
	 * @throws IOException
	 *             On any error during read, or if the buffer's capacity does
	 *             not match blockSize
	 */
	void writeBlock(long blockId, ByteBuffer data) throws IOException;

	/**
	 * Reads the block at the given position into the given buffer. The buffer
	 * must provide exactly blockSize bytes.
	 * 
	 * @param blockId
	 *            The id of the block to read
	 * @param data
	 *            the buffer to read the data into.
	 * @throws IOException
	 *             On any error during read, or if the buffer's capacity does
	 *             not match blockSize
	 */
	void readBlock(long blockId, ByteBuffer data) throws IOException;

	/**
	 * @return the blockSize
	 */
	int getBlockSize();

	/**
	 * @return the number of blocks available in the underlying data file.
	 */
	long getNumberOfBlocks() throws IOException;

	/**
	 * Truncates the underlying data file. Blocks with id 0,... firstBlock-1
	 * will be kept.
	 * 
	 * @param firstBlockId
	 *            The id first block to remove.
	 */
	void truncate(long firstBlockId) throws IOException;

	/**
	 * Clears the underlying data file.
	 * 
	 * @throws IOException
	 *             On any error while clearing the data-file.
	 */
	void clear() throws IOException;

	/**
	 * Removes the underlying data file.. This method can only be invoked after
	 * the instance is {@link #close() closed}.
	 * 
	 * @throws IllegalStateException
	 *             If this operation is invoked on an open instance.
	 */
	void delete() throws IOException;

}
