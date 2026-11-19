package de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.impl;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.secondaryIndex.impl.base.AbstractTreeMapSecondaryIndex;
import de.umr.chronicledb.index.OrderedIndex;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

class ConcurrentTreeMapSecondaryIndex<Key extends Comparable<Key>> extends AbstractTreeMapSecondaryIndex<Key> {
    private final Object insertLock = new Object();

    @Override
    public void insert(SecondaryIndexEntry<Key> entry) throws IllegalStateException {
        synchronized (insertLock) {
            super.insert(entry);
        }
    }

    @Override
    public boolean updatedEntry(SecondaryIndexEntry<Key> newEntry, Predicate<SecondaryIndexEntry<Key>> pred) {
        synchronized (insertLock) {
            return super.updatedEntry(newEntry, pred);
        }
    }

    @Override
    public int getSize() {
        synchronized (insertLock) {
            return super.getSize();
        }
    }

    @Override
    public void clear() {
        synchronized (insertLock) {
            super.clear();
        }
    }

    @Override
    public Optional<Range<Key>> getKeyRange() {
        synchronized (insertLock) {
            return super.getKeyRange();
        }
    }

    @Override
    protected List<SecondaryIndexEntry<Key>> rangeSnapshot(Range<Key> keyRange) {
        synchronized (insertLock) {
            return super.rangeSnapshot(keyRange);
        }
    }

    @Override
    public void flush(OrderedIndex<Key, SecondaryIndexEntry<Key>> delegate) throws IOException {
        synchronized (insertLock) {
            super.flush(delegate);
        }
    }
}
