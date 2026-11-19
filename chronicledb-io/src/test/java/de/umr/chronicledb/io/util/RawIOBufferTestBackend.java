package de.umr.chronicledb.io.util;

import java.io.EOFException;
import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;

/**
 * 
 */
public class RawIOBufferTestBackend<T extends Block> implements BufferBackend<Long, T> {

	private final AtomicLong			idSequence;

	private final BlockFactory			factory;

	private final RawBlockIO			io;

	private final Function<Block, T>	convert;

	private volatile int				failCount	= -1;

	public RawIOBufferTestBackend(BlockFactory factory, RawBlockIO io, Function<Block, T> convert) throws IOException {
		this.factory = factory;
		this.io = io;
		this.convert = convert;
		this.idSequence = new AtomicLong(io.getNumberOfBlocks() - 1);
	}

	public void setFailOnNextCall() {
		failCount = 1;
	}

	public void setFailIn(int calls) {
		failCount = calls;
	}

	private synchronized void fail() throws IOException {
		if ( failCount > 0 )
			failCount--;

		if ( failCount == 0 ) {
			failCount = -1;
			throw new IOException("Backend failure");
		}
	}

	public Long reserve() {
		return idSequence.incrementAndGet();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(Long key) throws IllegalStateException, IOException {
		fail();
		return io.getNumberOfBlocks() > key;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(Long key) throws IllegalStateException, IOException {
		fail();
		return true;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<T> fetch(Long key) throws IllegalStateException, IOException {
		fail();
		try {
			Block b = factory.create(io.getBlockSize());
			io.readBlock(key, b);
			return Optional.of(convert.apply(b));
		}
		catch (EOFException eof) {
			return Optional.empty();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(Long key, T value) throws IllegalStateException, IOException {
		fail();
		io.writeBlock(key, value);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete(Long key) throws IllegalStateException {
		throw new UnsupportedOperationException("Not supported");
	}

}
