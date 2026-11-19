package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Predicate;

import static de.umr.chronicledb.io.buffer.Buffer.ModResult.modified;
import static de.umr.chronicledb.io.buffer.Buffer.ModResult.unmodified;

public abstract class AbstractUpdatableTABPlusTree<K extends Comparable<K>, V> extends AbstractTABPlusTree<K, V> {

    protected AbstractUpdatableTABPlusTree(TABPlusConfig<K, V> config, ContainerStorageConfig storageConfig) throws IOException {
        super(config, storageConfig);
    }

    protected abstract Optional<Buffer.Writable<Long, TABPlusPage<K, V>>> retrieveForModify(ContainerStorage<TABPlusPage<K, V>> storage, long id) throws IOException;

    /**
     * Updates a single value matching the predicate.
     * It is assumed that:
     *      1. At least one value matching the predicate exists
     *      2. The new value has exactly the same serialized size as the value which it replaces
     * @param newValue The new value to replace the old one.
     * @param pred The predicate to identify the value to be replaced.
     * @throws IllegalStateException
     * @throws IOException
     */
    public void updateFirst(V newValue, Predicate<V> pred) throws IllegalStateException, IOException {
        ensureOpen();
        if (maxKey == null) return;
        final TABPlusIndexValueDescription<K, V> desc = config.getValueDescription();
        final KeyValue<K, V> elem = new KeyValue<>(desc.getKeyFunc().apply(newValue), newValue);
        synchronized (rightFlank) {
            if (updateRekOnFlank(elem, pred, desc, rightFlank.size() - 1)) {
                queryContext.invalidate();
                modCount.incrementAndGet();
            }
        }
    }

    boolean updateRekOnFlank(KeyValue<K, V> elem, Predicate<V> pred, TABPlusIndexValueDescription<K, V> desc, int level) throws IOException {
        if (level == TABPlusPage.LEAF_LEVEL) {
            return rightFlank.get(level).getPage().asLeaf().updateFirst(elem, desc, pred);
        } else {
            final IndexPage<K, V> index = rightFlank.get(level).getPage().asIndex();
            if (updateIndexPage(index, elem, pred, desc)) return true;
            else return updateRekOnFlank(elem, pred, desc, level - 1);
        }
    }

    private boolean updateIndexPage(IndexPage<K, V> index, KeyValue<K, V> elem, Predicate<V> pred, TABPlusIndexValueDescription<K, V> desc) throws IOException {
        Iterator<KeyValue<Integer, IndexEntry<K, V>>> indexEntries = index.findAllWithIndex(elem.getKey(), desc);
        Mutable<Boolean> success = new Mutable<>(false);
        while (!success.get() && indexEntries.hasNext()) {
            final KeyValue<Integer, IndexEntry<K, V>> next = indexEntries.next();
            final IndexEntry<K, V> currentIndexEntry = next.getValue();
            try (var child = retrieveForModify(storage, currentIndexEntry.getChildId()).orElseThrow()) {
                child.modify(p -> {
                    if (updateRek(p, elem, pred, desc)) {
                        success.set(true);
                        index.updateEntry(
                                next.getKey(),
                                new IndexEntry<>(
                                        currentIndexEntry.getKey(),
                                        currentIndexEntry.getChildId(),
                                        p.computeAggregates(desc).orElseThrow()
                                ),
                                desc
                        );
                        return modified();
                    }
                    return unmodified();
                });
            }
        }
        return success.get();
    }

    private boolean updateRek(TABPlusPage<K, V> page, KeyValue<K, V> elem, Predicate<V> pred, TABPlusIndexValueDescription<K, V> desc) throws IOException {
        if (page.isLeaf()) {
            return page.asLeaf().updateFirst(elem, desc, pred);
        } else {
            final IndexPage<K, V> index = page.asIndex();
            return updateIndexPage(index, elem, pred, desc);
        }
    }
}
