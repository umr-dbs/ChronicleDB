package de.umr.chronicledb.io.concurrent.container.impl;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import de.umr.chronicledb.common.concurrency.FineGrainedReadWriteLock;
import de.umr.chronicledb.common.concurrency.FineGrainedReadWriteLock.Locked;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;
import de.umr.chronicledb.io.container.impl.block.AbstractBlockFileContainer;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Thread-safe version of the {@link BlockFileContainer}. This implementation
 * uses fine-grained locks on the basis of ids. For a given id, it allows
 * concurrent reads, but only permits a single writer.
 */
public final class ConcurrentLockingBlockFileContainer extends AbstractBlockFileContainer implements ConcurrentContainer {

	/** The lock facility */
	private final FineGrainedReadWriteLock<Long> lock = new FineGrainedReadWriteLock<>();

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
	public ConcurrentLockingBlockFileContainer(Path directory, String name, int blockSize, boolean directIO,
		BlockFactory blockFactory) throws IOException {
		super(directory, name, blockSize, directIO, blockFactory);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException, IOException {
		try (Locked l = lock.getReadLock(id)) {
			return super.contains(id);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException, IOException {
		try (Locked l = lock.getReadLock(id)) {
			return super.isUpdateable(id);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException, IOException {
		try (Locked l = lock.getReadLock(id)) {
			return super.get(id);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long insert(Block value) throws IllegalStateException, IOException {
		long id = reserve();
		try (Locked l = lock.getWriteLock(id)) {
			update(id, value);
		}
		return id;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(long id, Block value) throws IllegalStateException, IOException {
		try (Locked l = lock.getWriteLock(id)) {
			super.update(id, value);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void remove(long id) throws IllegalStateException, IOException {
		try (Locked l = lock.getWriteLock(id)) {
			super.remove(id);
		}
	}
}
