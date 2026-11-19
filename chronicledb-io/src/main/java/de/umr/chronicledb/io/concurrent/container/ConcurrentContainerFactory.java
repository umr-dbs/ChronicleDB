package de.umr.chronicledb.io.concurrent.container;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * 
 */
public interface ConcurrentContainerFactory extends ContainerFactory {

	/**
	 * Creates a new concurrent container with the given name in the given directory.
	 * @param directory The directory.
	 * @param name The name of the container.
	 * @param blockFactory The block factory.
	 * @param blockSize The block size.
	 * @return A new concurrent container following the given specs.
	 * @throws IOException On any I/O error while creating the container.
	 */
	@Override
	ConcurrentContainer create(Path directory, String name, BlockFactory blockFactory, int blockSize) throws IOException;
	
}
