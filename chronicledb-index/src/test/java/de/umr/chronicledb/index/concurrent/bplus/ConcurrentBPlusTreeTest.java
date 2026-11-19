package de.umr.chronicledb.index.concurrent.bplus;

import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.BPlusTree;
import de.umr.chronicledb.index.bplus.base.AbstractBPlusTree;
import de.umr.chronicledb.index.bplus.base.AbstractBPlusTreeTest;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentLockingMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentLRUEviction;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainerFactory;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;

import java.io.IOException;

public class ConcurrentBPlusTreeTest extends AbstractBPlusTreeTest {

    @Override
    protected <Key extends Comparable<Key>, Value> AbstractBPlusTree<Key, Value> createTree(BPlusConfig<Key, Value> config) throws IOException {
        final ConcurrentContainerFactory cf = (directory, name, blockFactory, blockSize) -> new ConcurrentLockingBlockFileContainer(directory, name, blockSize, false, blockFactory);
        final ConcurrentBufferFactory bf = new ConcurrentBufferFactory() {
            @Override
            public <KE, VA> ConcurrentBuffer<KE, VA> create(int size, ConcurrentBufferBackend<KE, VA> backend) {
                return new ConcurrentLockingMapBuffer<>(size, backend, new ConcurrentLRUEviction<>());
            }
        };
        return new BPlusTree<>(config, ConcurrentContainerStorageConfig.create(cf,bf));
    }
}
