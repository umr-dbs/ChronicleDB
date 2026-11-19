package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.util.IOSupplier;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.BlockDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractIndexedOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block.BlockStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.locks.Lock;

/**
 * A concurrent variant of the {@link BlockDirectOutOfOrderQueue}.
 */
public final class ConcurrentBlockIndexedOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends AbstractConcurrentStoreBackedOutOfOrderQueue<Key,Value> {

	/**
	 * Creates a new BlockDirectOutOfOrderQueue instance
	 * @throws IOException On any error opening the backing store.
	 */
	public ConcurrentBlockIndexedOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int blockSize, boolean directIO, BlockFactory bf, int capacity) throws IOException {
		super(
			new BlockStore<>(file, blockSize, directIO, bf, capacity, valueDesc.getValueSerializer()),
			(backend) -> new AbstractIndexedOutOfOrderQueue<>(valueDesc.getKeyFunc(), backend) {});
	}


	/**
	 * {@inheritDoc}
	 */
	@Override
	protected <T> Cursor<T> lockCursorQuery(IOSupplier<Cursor<T>> func, Lock lock) throws IOException {
		try {
			lock.lock();
			// The direct queue does not require a locked cursor since all result data is duplicated
			return new LockingCursor<>(lock, func.get());
		} finally {
			lock.unlock();
		}
	}
}
