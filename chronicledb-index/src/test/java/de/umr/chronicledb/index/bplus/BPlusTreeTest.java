package de.umr.chronicledb.index.bplus;

import de.umr.chronicledb.index.bplus.base.AbstractBPlusTree;
import de.umr.chronicledb.index.bplus.base.AbstractBPlusTreeTest;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;

import java.io.IOException;

public class BPlusTreeTest extends AbstractBPlusTreeTest {

    @Override
    protected <Key extends Comparable<Key>, Value> AbstractBPlusTree<Key, Value> createTree(BPlusConfig<Key, Value> config) throws IOException {
        final ContainerFactory cf = (directory, name, blockFactory, blockSize) -> new BlockFileContainer(directory, name, blockSize, false, blockFactory);
        final BufferFactory bf = new BufferFactory() {
            @Override
            public <KE, VA> Buffer<KE, VA> create(int size, BufferBackend<KE, VA> backend) {
                return new MapBuffer<>(size, backend, new LRUEviction<>());
            }
        };
        return new BPlusTree<>(config, ContainerStorageConfig.create(cf,bf));
    }
}