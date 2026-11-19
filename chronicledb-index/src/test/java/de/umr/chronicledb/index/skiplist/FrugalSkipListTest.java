package de.umr.chronicledb.index.skiplist;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipListTest;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;

import java.io.IOException;

public class FrugalSkipListTest extends AbstractFrugalSkipListTest {

    final ContainerFactory cf = (directory, name, blockFactory, blockSize) -> new BlockFileContainer(directory, name, blockSize, false, blockFactory);

    final BufferFactory bf = new BufferFactory() {

        @Override
        public <KE, VA> Buffer<KE, VA> create(int size, BufferBackend<KE, VA> backend) {
            return new MapBuffer<>(size, backend, new LRUEviction<>());
        }
    };

    public FrugalSkipListTest() {
        super();
    }

    @Override
    protected <Key extends Comparable<Key>, Value> AbstractFrugalSkipList<Key, Value> createSkipList(SkipListConfig<Key, Value> config, IndexModificationCallback<Value> callback) throws IOException {
        return new FrugalSkipList<>(config, ContainerStorageConfig.create(cf, bf),callback);
    }
}
