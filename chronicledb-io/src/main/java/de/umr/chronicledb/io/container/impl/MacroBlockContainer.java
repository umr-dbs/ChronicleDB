package de.umr.chronicledb.io.container.impl;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.head.impl.ConcurrentHeadImpl;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * This is a basic implementation of {@link AbstractMacroBlockContainer}. This
 * implementation is not thread-safe.
 * 
 * @see AbstractMacroBlockContainer
 */
public final class MacroBlockContainer extends AbstractMacroBlockContainer {

	private static final BufferFactory BUFFER_FACTORY = new BufferFactory() {

		@Override
		public <K, V> Buffer<K, V> create(int size, BufferBackend<K, V> backend) {
			return new MapBuffer<>(size, backend, new LRUEviction<>());
		}
	};

	/**
	 * Creates a new MacroBlockContainer instance using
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
	public MacroBlockContainer(Path directory, String name, int macroBlockSize, boolean directIO,
		int bufferSize, int translationBufferSize, float spare, boolean copyOnGet, BlockFactory blockFactory)
		throws IOException {
		this(directory, name, macroBlockSize, directIO, bufferSize, translationBufferSize, spare, copyOnGet, blockFactory,
			AddressTranslationType.PERSISTENT);
	}

	/**
	 * Creates a new MacroBlockContainer instance using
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
	 * @param addressTranslationType
	 *            The type of address translation to use. See
	 *            {@link AddressTranslationType} for details.
	 * @throws IOException
	 *             On any error opening this container.
	 */
	public MacroBlockContainer(Path directory, String name, int macroBlockSize, boolean directIO,
		int bufferSize, int translationBufferSize, float spare, boolean copyOnGet, BlockFactory blockFactory,
		AddressTranslationType addressTranslationType)
		throws IOException {
		super(directory, name, macroBlockSize, directIO, bufferSize, translationBufferSize, spare, copyOnGet, blockFactory,
			BUFFER_FACTORY,
				ConcurrentHeadImpl::new,
			addressTranslationType);
	}
}
