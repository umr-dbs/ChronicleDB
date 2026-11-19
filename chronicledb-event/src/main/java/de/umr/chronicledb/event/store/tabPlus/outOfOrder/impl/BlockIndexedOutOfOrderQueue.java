package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractIndexedOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block.BlockStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.TreeSet;

/**
 * Block based out-of-order store implementation with index. This implementation uses a
 * sorted set to provide efficient range queries. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class BlockIndexedOutOfOrderQueue<Key extends Comparable<Key>, Value>
		extends AbstractIndexedOutOfOrderQueue<Key,Value, BlockStore<Value>> {

	/**
	 * Creates a new BlockIndexedOutOfOrderQueue instance
	 */
	public BlockIndexedOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int blockSize, boolean directIO, BlockFactory bf, int capacity) throws IOException {
		super(valueDesc.getKeyFunc(), new BlockStore<>(file, blockSize, directIO, bf, capacity, valueDesc.getValueSerializer()));
	}
}
