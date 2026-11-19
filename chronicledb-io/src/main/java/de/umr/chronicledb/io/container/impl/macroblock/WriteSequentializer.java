package de.umr.chronicledb.io.container.impl.macroblock;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.AddressTranslationLayer;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;

/**
 * This class ensures a sequential write pattern for append operations, by
 * delaying {@link TranslationBlock} writes. This has no impact on consistency
 * since the {@link AddressTranslationLayer} can be fully recovered.
 * 
 */
public final class WriteSequentializer implements Closeable {

	private final RawBlockIO						ioLayer;

	private final BlockFactory						blockFactory;

	private final AtomicLong						writeSequence;

	private final SortedMap<Long, TranslationBlock>	writeQueue;

	private final MacroBlockBufferBackend			macroBlockBackend;

	private final TranslationBufferBackend			translationBlockBackend;

	/**
	 * Creates a new WriteSequentializer instance
	 * 
	 * @param ioLayer The I/O layer.
	 * @param blockFactory The block factory.
	 */
	public WriteSequentializer(RawBlockIO ioLayer, BlockFactory blockFactory) {
		this.ioLayer = ioLayer;
		this.blockFactory = blockFactory;
		this.writeSequence = new AtomicLong(-1L);
		this.writeQueue = new TreeMap<>();
		this.macroBlockBackend = new MacroBlockBufferBackend();
		this.translationBlockBackend = new TranslationBufferBackend();
	}

	/**
	 * @return the macroBlockBackend
	 */
	public ConcurrentBufferBackend<Long, MacroBlock> getMacroBlockBackend() {
		return this.macroBlockBackend;
	}

	/**
	 * @return the translationBlockBackend
	 */
	public ConcurrentBufferBackend<Long, TranslationBlock> getTranslationBlockBackend() {
		return this.translationBlockBackend;
	}

	public void close() throws IOException {
		synchronized (writeQueue) {
			for (Entry<Long, TranslationBlock> e : writeQueue.entrySet())
				ioLayer.writeBlock(e.getKey(), e.getValue());
		}
	}

	class MacroBlockBufferBackend implements ConcurrentBufferBackend<Long, MacroBlock> {

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean contains(Long key) throws IllegalStateException, IOException {
			assert key >= 0L;
			return key < ioLayer.getNumberOfBlocks();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean isUpdateable(Long key) throws IllegalStateException {
			assert key >= 0L;
			return true;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Optional<MacroBlock> fetch(Long key) throws IllegalStateException, IOException {
			assert key >= 0L;
			Block result = blockFactory.create(ioLayer.getBlockSize());
			try {
				ioLayer.readBlock(key, result);
				return Optional.of(MacroBlock.load(ioLayer.getBlockSize(), result));
			}
			catch (EOFException eof) {
				return Optional.empty();
			}
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void update(Long key, MacroBlock value) throws IllegalStateException, IOException {
			assert key >= 0L;
			synchronized (writeQueue) {
				if ( !writeQueue.isEmpty() ) {
					SortedMap<Long, TranslationBlock> toWrite = writeQueue.subMap(0L, key);
					for (Entry<Long, TranslationBlock> e : toWrite.entrySet())
						ioLayer.writeBlock(e.getKey(), e.getValue());
					toWrite.clear();
				}
			}
			ioLayer.writeBlock(key, value);
			writeSequence.updateAndGet(x -> Math.max(x, key));
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void delete(Long key) throws IllegalStateException {
			throw new UnsupportedOperationException("Delete not supported for this backend.");
		}
	}

	class TranslationBufferBackend implements ConcurrentBufferBackend<Long, TranslationBlock> {

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean contains(Long key) throws IllegalStateException, IOException {
			assert key >= 0L;
			if ( key < ioLayer.getNumberOfBlocks() )
				return true;
			synchronized (writeQueue) {
				return writeQueue.containsKey(key);
			}
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean isUpdateable(Long key) throws IllegalStateException {
			assert key >= 0L;
			return true;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Optional<TranslationBlock> fetch(Long key) throws IllegalStateException, IOException {
			assert key >= 0L;
			{
				TranslationBlock check;
				synchronized (ioLayer) {
					check = writeQueue.get(key);
					if ( check != null )
						return Optional.of(check);
				}
			}

			Block result = blockFactory.create(ioLayer.getBlockSize());
			try {
				ioLayer.readBlock(key, result);
				return Optional.of(TranslationBlock.load(ioLayer.getBlockSize(), result));
			}
			catch (EOFException eof) {
				return Optional.empty();
			}
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void update(Long key, TranslationBlock value) throws IllegalStateException, IOException {
			assert key >= 0L;
			synchronized (writeQueue) {
				if ( key - 1 > writeSequence.get() ) {
					writeQueue.put(key, value);
					return;
				}
			}
			ioLayer.writeBlock(key, value);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void delete(Long key) throws IllegalStateException {
			throw new UnsupportedOperationException("Delete not supported for this backend.");
		}
	}
}
