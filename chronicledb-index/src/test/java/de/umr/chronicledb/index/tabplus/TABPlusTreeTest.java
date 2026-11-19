package de.umr.chronicledb.index.tabplus;

import java.io.IOException;
import java.nio.file.Path;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTreeTest;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;
import de.umr.chronicledb.io.raw.BlockFactory;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

/**
 * 
 */
public class TABPlusTreeTest extends AbstractTABPlusTreeTest {
	
	final ContainerFactory cf = (directory, name, blockFactory, blockSize) -> new BlockFileContainer(directory, name, blockSize, false, blockFactory);

	final BufferFactory bf = new BufferFactory() {

		@Override
		public <KE, VA> Buffer<KE, VA> create(int size, BufferBackend<KE, VA> backend) {
			return new MapBuffer<>(size, backend, new LRUEviction<>());
		}
	};

	public TABPlusTreeTest(boolean useInsert, boolean orderedBulkInsert) {
		super(useInsert,orderedBulkInsert);
	}

	/**
	 * @throws IOException
	 * @{inheritDoc}
	 */
	@Override
	protected <Key extends Comparable<Key>, Value> AbstractTABPlusTree<Key, Value> createTree(
			TABPlusConfig<Key, Value> config, IndexModificationCallback<Value> callback) throws IOException {
		return new TABPlusTree<>(config, ContainerStorageConfig.create(cf, bf),callback);
	}
}
