package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.mapped.MemoryMappedStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Memory-mapped out-of-order store implementation. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class MemoryMappedDirectOutOfOrderQueue<Key extends Comparable<Key>, Value> extends AbstractDirectOutOfOrderQueue<Key,Value> {

	/**
	 * Creates a new ImMemoryOutOfOrderQueue instance
	 * @throws IOException On any error opening the backing store.
	 */
	public MemoryMappedDirectOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int capacity) throws IOException {
		super(valueDesc.getKeyFunc(), new MemoryMappedStore<>(capacity, file, valueDesc.getValueSerializer()));
	}
}
