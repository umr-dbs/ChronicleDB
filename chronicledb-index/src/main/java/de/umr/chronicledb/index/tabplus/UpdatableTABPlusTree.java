package de.umr.chronicledb.index.tabplus;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.base.*;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;

import java.io.IOException;
import java.util.Optional;

public class UpdatableTABPlusTree<K extends Comparable<K>, V> extends AbstractUpdatableTABPlusTree<K, V> {

    public UpdatableTABPlusTree(TABPlusConfig<K, V> config, ContainerStorageConfig storageConfig) throws IOException {
        super(config, storageConfig);
    }

    @Override
    protected Optional<Buffer.Writable<Long, TABPlusPage<K, V>>> retrieveForModify(ContainerStorage<TABPlusPage<K, V>> storage, long id) throws IOException {
        return storage.getBuffer().getWritableInstance(id);
    }

    @Override
    protected OutOfOrderMerger<K, V> getOutOfOrderMerger(TABPlusConfig<K, V> config, IndexModificationCallback<V> callback, ContainerStorage<TABPlusPage<K, V>> storage, TABPlusStateSnapshot<K, V> snapshot, boolean dataOrdered) {
        if (dataOrdered)
            return new AbstractBulkOutOfOrderMerger<>(config, snapshot, callback) {

                @Override
                protected long doReserveId() throws IOException {
                    return storage.getContainer().reserve();
                }

                @Override
                protected void persist(long id, TABPlusPage<K, V> page) throws IOException {
                    storage.getContainer().update(id, page.getBlock());
                }

                @Override
                protected void flush(long id) throws IOException {
                    storage.getBuffer().flush(id);
                }

                @Override
                protected Optional<Buffer.Writable<Long, TABPlusPage<K, V>>> retrieveForModify(long id) throws IOException {
                    return UpdatableTABPlusTree.this.retrieveForModify(storage, id);
                }

                @Override
                public void close() {
                    // Nothing to do
                }
            };
        else
            return new AbstractOutOfOrderMerger<>(config, snapshot, callback) {
                @Override
                protected long doReserveId() throws IOException {
                    return storage.getContainer().reserve();
                }

                @Override
                protected void persist(long id, TABPlusPage<K, V> page) throws IOException {
                    storage.getContainer().update(id, page.getBlock());
                }

                @Override
                protected Optional<Buffer.Writable<Long, TABPlusPage<K, V>>> retrieveForModify(long id) throws IOException {
                    return UpdatableTABPlusTree.this.retrieveForModify(storage, id);
                }

                @Override
                public void close() {
                    // Nothing to do
                }
            };
    }

    @Override
    protected AbstractQueryScope<K, V> createQueryScope(TABPlusConfig<K, V> config, ContainerStorage<TABPlusPage<K, V>> storage, TABPlusStateSnapshot<K, V> snapshot) {
        return new AbstractQueryScope<>(config, snapshot) {

            @Override
            protected Optional<Buffer.ReadOnly<Long, TABPlusPage<K, V>>> retrieve(long id) throws IOException {
                return storage.getBuffer().getReadOnlyInstance(id);
            }
        };
    }
}
