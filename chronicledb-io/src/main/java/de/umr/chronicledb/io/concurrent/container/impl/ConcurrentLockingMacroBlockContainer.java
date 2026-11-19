package de.umr.chronicledb.io.concurrent.container.impl;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import de.umr.chronicledb.common.concurrency.FineGrainedReadWriteLock;
import de.umr.chronicledb.common.concurrency.FineGrainedReadWriteLock.Locked;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentLockingMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentLRUEviction;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.impl.MacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.head.impl.ConcurrentHeadImpl;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Thread-safe version of the {@link MacroBlockContainer}. This implementation
 * uses fine-grained locks on the basis of ids. For a given id, it allows
 * concurrent reads, but only permits a single writer.
 * 
 * @see AbstractMacroBlockContainer
 */
public final class ConcurrentLockingMacroBlockContainer extends AbstractMacroBlockContainer implements ConcurrentContainer {

	/** The lock facility */
	private final FineGrainedReadWriteLock<Long>	lock			= new FineGrainedReadWriteLock<>();

	private static final BufferFactory				BUFFER_FACTORY	= new BufferFactory() {

																		@Override
																		public <K, T> Buffer<K, T> create(int size,
																			BufferBackend<K, T> backend) {
																			return new ConcurrentLockingMapBuffer<>(
																				size,
																				(ConcurrentBufferBackend<K, T>) backend,
																				new ConcurrentLRUEviction<>());
																		}
																	};

	/**
	 * Creates a new ConcurrentLockingMacroBlockContainer instance using
	 * {@link AddressTranslationType#PERSISTENT} as address translation.
	 * 
	 * @param directory
	 *            The directory to store the container in.
	 * @param name
	 *            The name of the container.
	 * @param macroBlockSize
	 *            The size of the {@link MacroBlock MacroBlocks}.
	 * @param directIO
	 *            <code>true</code> if for direct I/O, <code>false</code>
	 *            otherwise.
	 * @param bufferSize
	 *            The size of the {@link MacroBlock} buffer in number of
	 *            elements.
	 * @param translationBufferSize
	 *            The size of the translation layer buffer in number of
	 *            elements.
	 * @param spare
	 *            The spare space to reserve inside {@link MacroBlock
	 *            MacroBlocks} for subsequent updates in percent.
	 * @param copyOnGet
	 *            If <code>false</code>, the bytes of the {@link Block blocks}
	 *            returned via {@link #get(long)} may be a direct reference into
	 *            the corresponding {@link MacroBlock}. Otherwise those bytes
	 *            are always copied into a dedicated buffer.
	 * @param blockFactory
	 *            The block factory to use.
	 * @throws IOException
	 *             On any error opening this container.
	 */
	public ConcurrentLockingMacroBlockContainer(Path directory, String name, int macroBlockSize, boolean directIO,
		int bufferSize, int translationBufferSize, float spare, boolean copyOnGet, BlockFactory blockFactory)
		throws IOException {
		this(directory, name, macroBlockSize, directIO, bufferSize, translationBufferSize, spare, copyOnGet,
			blockFactory, AddressTranslationType.PERSISTENT);
	}

	/**
	 * Creates a new ConcurrentLockingMacroBlockContainer instance
	 * 
	 * @param directory
	 *            The directory to store the container in.
	 * @param name
	 *            The name of the container.
	 * @param macroBlockSize
	 *            The size of the {@link MacroBlock MacroBlocks}.
	 * @param directIO
	 *            <code>true</code> if for direct I/O, <code>false</code>
	 *            otherwise.
	 * @param bufferSize
	 *            The size of the {@link MacroBlock} buffer in number of
	 *            elements.
	 * @param translationBufferSize
	 *            The size of the translation layer buffer in number of
	 *            elements.
	 * @param spare
	 *            The spare space to reserve inside {@link MacroBlock
	 *            MacroBlocks} for subsequent updates in percent.
	 * @param copyOnGet
	 *            If <code>false</code>, the bytes of the {@link Block blocks}
	 *            returned via {@link #get(long)} may be a direct reference into
	 *            the corresponding {@link MacroBlock}. Otherwise those bytes
	 *            are always copied into a dedicated buffer.
	 * @param blockFactory
	 *            The block factory to use.
	 * @param addressTranslationType
	 *            The type of address translation to use. See
	 *            {@link AddressTranslationType} for details.
	 * @throws IOException
	 *             On any error opening this container.
	 */
	public ConcurrentLockingMacroBlockContainer(Path directory, String name, int macroBlockSize, boolean directIO,
		int bufferSize, int translationBufferSize, float spare, boolean copyOnGet, BlockFactory blockFactory,
		AddressTranslationType addressTranslationType)
		throws IOException {
		super(directory, name, macroBlockSize, directIO, bufferSize, translationBufferSize, spare, copyOnGet,
			blockFactory,
			BUFFER_FACTORY,
				ConcurrentHeadImpl::new, addressTranslationType);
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
