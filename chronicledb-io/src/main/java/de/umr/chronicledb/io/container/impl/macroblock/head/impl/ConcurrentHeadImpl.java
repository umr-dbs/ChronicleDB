package de.umr.chronicledb.io.container.impl.macroblock.head.impl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.OptionalLong;
import java.util.function.BiFunction;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBModResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.head.Head;
import de.umr.chronicledb.io.container.impl.macroblock.head.HeadFactory.HeadBackend;
import de.umr.chronicledb.io.raw.Block;

/**
 * Thread safe implementation of the {@link Head} interface.
 */
public final class ConcurrentHeadImpl implements Head {

	/** The most recent MacroBlock */
	private volatile Managed<Long, MacroBlock>	current;

	/** The function used to flush blocks to persistent storage */
	private final HeadBackend					backend;

	public ConcurrentHeadImpl(Managed<Long, MacroBlock> current, HeadBackend backend) {
		this.current = current;
		this.backend = backend;
	}

	/**
	 * {@inheritDoc}
	 */
	public synchronized long add(long id, Block block) throws IOException {
		// The bytes to write
		ByteBuffer bytes = block.getBytes();

		Deque<Managed<Long, MacroBlock>> blockQueue = new ArrayDeque<>();
		Long result;

		try {
			result = addRek(current, id, bytes, blockQueue);
		}
		catch (WrappingIOException wio) {
			throw wio.getCause();
		}

		while (blockQueue.size() > 1) {
			Managed<Long, MacroBlock> entry = blockQueue.pollFirst();
			entry.close();
			backend.flushEntry(entry.getKey());
		}

		this.current = blockQueue.pollFirst();
		return result;
	}

	/**
	 * Recursively processes the addition of the given data. If it does not
	 * completely fit into the {@link #current current block}, new blocks are
	 * obtained and the remainder is stored accordingly
	 * 
	 * @param target
	 *            The current most recent {@link MacroBlock}.
	 * @param id
	 *            The id of the new entry.
	 * @param bytes
	 *            The (remaining) bytes to store for the new entry.
	 * @param blockQueue
	 *            Holds the blocks that were touched during the recursive add
	 *            operation.
	 * @return The id of the {@link MacroBlock}, that contains the (first
	 *         portion of the) entry.
	 */
	private Long addRek(Managed<Long, MacroBlock> target, final long id, final ByteBuffer bytes,
		final Deque<Managed<Long, MacroBlock>> blockQueue) throws IOException {
		blockQueue.add(target);

		Long[] result = { target.getKey() };

		// Insert entry or overflow ?
		BiFunction<MacroBlock, OptionalLong, MBModResult> func = bytes.position() == 0 ? (mb, followUp) -> mb
			.addEntry(id, bytes, followUp) : (mb, followUp) -> mb.addProlog(id, bytes, followUp);

		target.modify(mb -> {
			MBModResult res = func.apply(mb, OptionalLong.empty());

			// Fully fitted. OK!
			if ( res == MBModResult.SUCCESS ) {
				// Set result
				return ModResult.modified();
			}

			// Add partially if possible. This means:
			// Attach a new MacroBlock to the buffer and re-call add with a follow-up id.
			// Create overflow block
			try {
				Managed<Long, MacroBlock> next = backend.nextBlock();
				res = func.apply(mb, OptionalLong.of(next.getKey()));
				// Release spare space
				mb.discardSpare();
				// Proceed recursively and release
				if ( res == MBModResult.PARTIAL ) {
					addRek(next, id, bytes, blockQueue);
				}
				else {
					result[0] = addRek(next, id, bytes, blockQueue);
				}
				return ModResult.modified();
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}
		});
		return result[0];
	}

	/**
	 * {@inheritDoc}
	 */
	public synchronized void close() {
		current.close();
	}
}