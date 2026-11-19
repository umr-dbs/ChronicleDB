package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractInMemoryOutOfOrderQueue;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * This is a concurrent implementation of the {@link de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.InMemoryOutOfOrderQueue}.
 * It allows for concurrent insertions and queries.
 * However, if a {@link #merge() merge} is in progress, all insertions are blocked.
 */
public final class ConcurrentInMemoryOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends AbstractInMemoryOutOfOrderQueue<Key,Value>
		implements ConcurrentOutOfOrderStore<Key,Value> {

	private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

	/**
	 * Creates a new ImMemoryOutOfOrderQueue instance
	 */
	public ConcurrentInMemoryOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, int maxSize) {
		super(valueDesc,maxSize, ConcurrentSkipListSet::new);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void insert(Value value) throws IllegalStateException, BufferOverflowException {
		lock.readLock().lock();
		try {
			super.insert(value);
		} finally {
			lock.readLock().unlock();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public OutOfOrderStore.MergeContext<Value> merge() {
		return new LockingMergeContext<>(lock.writeLock(), super.merge());
	}
}
