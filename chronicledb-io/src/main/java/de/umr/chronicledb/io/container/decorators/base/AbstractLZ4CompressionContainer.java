package de.umr.chronicledb.io.container.decorators.base;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Iterator;
import java.util.Optional;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import net.jpountz.lz4.LZ4Compressor;
import net.jpountz.lz4.LZ4Factory;
import net.jpountz.lz4.LZ4FastDecompressor;

/**
 * Applies LZ4 compression to blocks before passing them to an underlying
 * container instance.
 */
public abstract class AbstractLZ4CompressionContainer implements Container {

	private static final class CompressorBlock implements Block {

		private final ByteBuffer buffer;

		public CompressorBlock(ByteBuffer buffer) {
			this.buffer = buffer;
		}

		void reset() {
			buffer.position(0).limit(buffer.capacity());
		}

		void fix() {
			buffer.flip();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public int getSize() {
			return buffer.limit();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public ByteBuffer getBytes() {
			return buffer.slice();
		}
	}
	
	private static final class RotatingCBlock {
		
		private final CompressorBlock c1;
		private final CompressorBlock c2;
		private int turn = 0;
		
		private RotatingCBlock(int blockSize) {
			this.c1 = new CompressorBlock(ByteBuffer.allocate(blockSize));
			this.c2 = new CompressorBlock(ByteBuffer.allocate(blockSize));
		}
		
		private CompressorBlock get() {
			if ( turn == 0 ) {
				turn = 1;
				return c1;
			}
			else {
				turn = 0;
				return c2;
			}
		}
	}

	private final Container						delegate;

	private final int							blockSize;

	private final int							compressionAllocationSize;

	private final BlockFactory					factory;

	private final LZ4Compressor					compressor;

	private final LZ4FastDecompressor			decompressor;

	private final ThreadLocal<RotatingCBlock>	cBlocks	= new ThreadLocal<>() {

															/**
															 * {@inheritDoc}
															 */
															@Override
															protected RotatingCBlock initialValue() {
																return new RotatingCBlock(compressionAllocationSize);
															}

														};

	/**
	 * Creates a new LZ4CompressionContainer instance
	 * 
	 * @param container
	 *            The underlying container.
	 * @param blockSize
	 *            The block size.
	 * @param bf
	 *            The block factory.
	 */
	protected <T extends Container & VariableBlockSize> AbstractLZ4CompressionContainer(T container, int blockSize,
		BlockFactory bf) {
		this.delegate = container;
		this.blockSize = blockSize;
		this.factory = bf;
		this.compressor = LZ4Factory.fastestInstance().fastCompressor();
		this.decompressor = LZ4Factory.fastestInstance().fastDecompressor();
		this.compressionAllocationSize = compressor.maxCompressedLength(blockSize);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException, IOException {
		return this.delegate.get(id).map(cb -> {
			Block result = factory.create(blockSize);
			decompressor.decompress(cb.getBytes(), result.getBytes());
			return result;
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(long id, Block value) throws IllegalStateException, IOException {
		this.delegate.update(id, compress(value));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long insert(Block value) throws IllegalStateException, IOException {
		return this.delegate.insert(compress(value));
	}

	private Block compress(Block value) {
		ByteBuffer bytes = value.getBytes();
		if ( value.getSize() != blockSize ) {
			throw new IllegalArgumentException(
				String.format("Update failed. Invalid block size. Expected: %d, actual: %d.", blockSize,
					value.getSize()));
		}
		else if ( bytes.remaining() != value.getSize() ) {
			throw new IllegalArgumentException(
				String.format("Update failed. Size (%d) and remaining bytes (%d) of given block differ.",
					value.getSize(),
					bytes.remaining()));
		}

		CompressorBlock cb = cBlocks.get().get();
		cb.reset();
		compressor.compress(bytes, cb.buffer);
		cb.fix();
		return cb;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() throws IOException {
		this.delegate.close();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete() throws IOException, IllegalStateException {
		this.delegate.delete();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return this.delegate.isOpen();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserve() throws IllegalStateException, IOException {
		return this.delegate.reserve();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException, IOException {
		return this.delegate.contains(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException, IOException {
		return this.delegate.isUpdateable(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void remove(long id) throws IllegalStateException, IOException {
		this.delegate.remove(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds() throws IOException {
		return this.delegate.getIds();
	}
}
