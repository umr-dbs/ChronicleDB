package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.util.IOSupplier;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.BlockDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractIndexedOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.mapped.MemoryMappedStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.locks.Lock;

/**
 * A concurrent variant of the {@link BlockDirectOutOfOrderQueue}.
 */
public final class ConcurrentMemoryMappedIndexedOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends AbstractConcurrentStoreBackedOutOfOrderQueue<Key,Value> {

	/**
	 * Creates a new BlockDirectOutOfOrderQueue instance
	 * @throws IOException On any error opening the backing store.
	 */
	public ConcurrentMemoryMappedIndexedOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int capacity) throws IOException {
		super(
			new MemoryMappedStore<>(capacity, file, valueDesc.getValueSerializer()),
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
