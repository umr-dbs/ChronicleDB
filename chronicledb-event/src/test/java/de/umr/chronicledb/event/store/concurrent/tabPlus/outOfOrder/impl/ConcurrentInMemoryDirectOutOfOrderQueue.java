package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.InMemoryDirectOutOfOrderQueue;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

/**
 * In-memory out-of-order store implementation. This implementation uses a
 * sorted set to store data in ascending key-order. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class ConcurrentInMemoryDirectOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends InMemoryDirectOutOfOrderQueue<Key,Value>
		implements ConcurrentOutOfOrderStore<Key, Value> {

	private static final Logger log = LogManager.getLogger();

	private static final BufferOverflowException OVERFLOW = new BufferOverflowException();

	private final ReentrantLock lock = new ReentrantLock();


	/**
	 * Creates a new ConcurrentInMemoryDirectOutOfOrderQueue instance
	 * @param valueDesc
	 * @param maxSize
	 */
	public ConcurrentInMemoryDirectOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, int maxSize) {
		super(valueDesc, maxSize);
	}

	@Override
	public MergeContext<Value> merge() {
		return new LockingMergeContext<>(lock, ConcurrentInMemoryDirectOutOfOrderQueue.super.merge());
	}

	@Override
	public void insert(Value value) throws IllegalStateException, BufferOverflowException {
		try {
			lock.lock();
			super.insert(value);
		} finally {
			lock.unlock();
		}
	}

	@Override
	public Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate, Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException {
		try {
			lock.lock();
			return super.filter(keyRange, predicate, smaPredicate);
		} finally {
			lock.unlock();
		}
	}

	@Override
	public AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
		try {
			lock.lock();
			return super.getAggregates(keyRange, aggregates);
		} finally {
			lock.unlock();
		}
	}

	@Override
	public Optional<Range<Key>> getKeyRange() {
		try {
			lock.lock();
			return super.getKeyRange();
		} finally {
			lock.unlock();
		}
	}

	@Override
	public void close() {
		try {
			lock.lock();
			super.close();
		} finally {
			lock.unlock();
		}
	}
}
