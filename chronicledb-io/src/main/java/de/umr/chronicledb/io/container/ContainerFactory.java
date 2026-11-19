package de.umr.chronicledb.io.container;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Interface for {@link Container} factories
 */
@FunctionalInterface
public interface ContainerFactory {

	/**
	 * Creates a new container with the given name in the given directory.
	 * @param directory The directory.
	 * @param name The name of the container.
	 * @param blockFactory The block factory.
	 * @param blockSize The block size.
	 * @return A new container following the given specs.
	 * @throws IOException On any I/O error while creating the container.
	 */
	Container create(Path directory, String name, BlockFactory blockFactory, int blockSize) throws IOException;

}
