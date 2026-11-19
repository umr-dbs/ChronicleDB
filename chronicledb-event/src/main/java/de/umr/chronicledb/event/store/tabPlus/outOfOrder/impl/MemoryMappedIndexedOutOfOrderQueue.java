package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractIndexedOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.mapped.MemoryMappedStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;

import java.io.IOException;
import java.nio.file.Path;
import java.util.TreeSet;

/**
 * Memory-mapped out-of-order store implementation with index. This implementation uses a
 * sorted set to provide efficient range queries. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class MemoryMappedIndexedOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends AbstractIndexedOutOfOrderQueue<Key,Value, MemoryMappedStore<Value>> {

	/**
	 * Creates a new MemoryMappedIndexedOutOfOrderQueue instance
	 * @throws IOException On any error opening the backing store.
	 */
	public MemoryMappedIndexedOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int capacity) throws IOException {
		super(valueDesc.getKeyFunc(), new MemoryMappedStore<>(capacity, file, valueDesc.getValueSerializer()));
	}
}
