package de.umr.chronicledb.io.container.impl;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;
import de.umr.chronicledb.io.container.impl.block.AbstractBlockFileContainer;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Container for storing {@link Block blocks} of fixed size. This implementation
 * is NOT thread safe. See {@link ConcurrentLockingBlockFileContainer} for a
 * thread-safe variant.
 */
public final class BlockFileContainer extends AbstractBlockFileContainer {

	/**
	 * Creates a new instance from the given spec.
	 * 
	 * @param directory
	 *            The directory the files will be stored in.
	 * @param name
	 *            The name of this container. All files will be prefixed with
	 *            this name, hence the name must be unique within a directory.
	 * @param blockSize
	 *            The blockSize in bytes.
	 * @param directIO
	 *            Flag indicating whether to use direct I/O.
	 * @param blockFactory
	 *            The factory to create new blocks.
	 * @throws IOException
	 *             On any error while creating the container.
	 */
	public BlockFileContainer(Path directory, String name, int blockSize, boolean directIO, BlockFactory blockFactory)
		throws IOException {
		super(directory, name, blockSize, directIO, blockFactory);
	}
}
