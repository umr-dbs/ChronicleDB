package de.umr.chronicledb.index.concurrent.tabplus;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.tabplus.base.*;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class ConcurrentUpdatableTABPlusTree<K extends Comparable<K>, V> extends AbstractUpdatableTABPlusTree<K, V> {
    private volatile ConcurrentHashMap<Long, TABPlusPage<K, V>> snapshots = new ConcurrentHashMap<>();

    public ConcurrentUpdatableTABPlusTree(TABPlusConfig<K, V> config, ConcurrentContainerStorageConfig storageConfig) throws IOException {
        super(config, storageConfig);
    }

    @Override
    protected Optional<Buffer.Writable<Long, TABPlusPage<K, V>>> retrieveForModify(ContainerStorage<TABPlusPage<K, V>> storage, long id) throws IOException {
        // Create a copy for incoming queries if required
        try {
            snapshots.compute(id, (key, old) -> {
                if (old == null) {
                    try (Buffer.ReadOnly<Long, TABPlusPage<K, V>> rop =
                                 storage.getBuffer().getReadOnlyInstance(key).orElseThrow()) {
                        return rop.getValue()
                                .copy(config.getBlockFactory());
                    } catch (IOException e) {
                        throw new WrappingIOException(e);
                    }
                } else {
                    return old;
                }
            });
        } catch (WrappingIOException wio) {
            throw wio.getCause();
        }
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
                    return ConcurrentUpdatableTABPlusTree.this.retrieveForModify(storage, id);
                }

                @Override
                public void close() {
                    // For all new queries the merged stuff will be visible
                    snapshots = new ConcurrentHashMap<>();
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
                    return ConcurrentUpdatableTABPlusTree.this.retrieveForModify(storage, id);
                }

                @Override
                public void close() {
                    // For all new queries the merged stuff will be visible
                    snapshots = new ConcurrentHashMap<>();
                }
            };
    }

    @Override
    protected AbstractQueryScope<K, V> createQueryScope(TABPlusConfig<K, V> config, ContainerStorage<TABPlusPage<K, V>> storage, TABPlusStateSnapshot<K, V> snapshot) {
        return new AbstractQueryScope<>(config, snapshot) {

            // Refer to correct version of readOnlyCopies
            final ConcurrentHashMap<Long, TABPlusPage<K, V>> localSnapshots = snapshots;

            @SuppressWarnings({ "unchecked", "rawtypes" })
            @Override
            protected Optional<Buffer.ReadOnly<Long, TABPlusPage<K, V>>> retrieve(long id) throws IOException {
                Optional[] result = new Optional[1];

                try {
                    localSnapshots.compute(id, (key, old) -> {
                        // No copy... return page associated with buffer
                        if ( old == null ) {
                            try {
                                result[0] = storage.getBuffer().getReadOnlyInstance(key);
                                return null;
                            }
                            catch (IOException e) {
                                throw new WrappingIOException(e);
                            }
                        }
                        // There is a copy. Return it.
                        else {
                            result[0] = Optional.of(new TransientReadOnly<>(id, old));
                            return old;
                        }
                    });
                }
                catch (WrappingIOException wio) {
                    throw wio.getCause();
                }
                return result[0];
            }
        };
    }
}
