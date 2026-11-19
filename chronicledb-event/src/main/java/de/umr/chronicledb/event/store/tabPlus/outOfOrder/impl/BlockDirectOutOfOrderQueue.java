package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block.BlockStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Block based out-of-order store implementation. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class BlockDirectOutOfOrderQueue<Key extends Comparable<Key>, Value> extends AbstractDirectOutOfOrderQueue<Key,Value> {

	/**
	 * Creates a new BlockDirectOutOfOrderQueue instance
	 * @throws IOException On any error opening the backing store.
	 */
	public BlockDirectOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, Path file, int blockSize, boolean directIO, BlockFactory bf, int capacity) throws IOException {
		super(valueDesc.getKeyFunc(), new BlockStore<>(file, blockSize, directIO, bf, capacity, valueDesc.getValueSerializer()));
	}
}
