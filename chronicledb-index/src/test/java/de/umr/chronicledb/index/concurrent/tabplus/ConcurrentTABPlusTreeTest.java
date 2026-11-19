package de.umr.chronicledb.index.concurrent.tabplus;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTreeTest;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentLockingMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentLRUEviction;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainerFactory;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;
import de.umr.chronicledb.io.raw.BlockFactory;


/**
 * 
 */
public class ConcurrentTABPlusTreeTest extends AbstractTABPlusTreeTest{

	ConcurrentContainerFactory cf = (directory, name, blockFactory, blockSize) -> new ConcurrentLockingBlockFileContainer(directory, name, blockSize, false, blockFactory);

	ConcurrentBufferFactory bf = new ConcurrentBufferFactory() {
		@Override
		public <KE, VA> ConcurrentBuffer<KE, VA> create(int size, ConcurrentBufferBackend<KE, VA> backend) {
			return new ConcurrentLockingMapBuffer<>(size, backend, new ConcurrentLRUEviction<>());
		}
	};

	public ConcurrentTABPlusTreeTest(boolean unorderedOOOMerge, boolean orderedBulkInsert) {
		super(unorderedOOOMerge, orderedBulkInsert);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	protected <Key extends Comparable<Key>, Value> AbstractTABPlusTree<Key, Value> createTree(
			TABPlusConfig<Key, Value> config, IndexModificationCallback<Value> callback) throws IOException {
		return new ConcurrentTABPlusTree<>(config, ConcurrentContainerStorageConfig.create(cf, bf),callback);
	}
}
