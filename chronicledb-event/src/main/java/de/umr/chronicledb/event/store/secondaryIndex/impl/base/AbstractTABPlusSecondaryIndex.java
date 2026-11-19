package de.umr.chronicledb.event.store.secondaryIndex.impl.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MergeCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.tabplus.base.AbstractUpdatableTABPlusTree;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Predicate;

public abstract class AbstractTABPlusSecondaryIndex<K extends Comparable<K>> implements SecondaryIndex<K> {

    private final AbstractUpdatableTABPlusTree<K, SecondaryIndexEntry<K>> delegate;
    private final AbstractTreeMapSecondaryIndex<K> inMemory;

    private final int inMemorySize;

    protected AbstractTABPlusSecondaryIndex(AbstractUpdatableTABPlusTree<K, SecondaryIndexEntry<K>> delegate, AbstractTreeMapSecondaryIndex<K> inMemory, int inMemorySize) {
        this.delegate = delegate;
        this.inMemory = inMemory;
        this.inMemorySize = inMemorySize;
    }

    @Override
    public Optional<Range<K>> getKeyRange() {
        var inMemoryKeyRange = inMemory.getKeyRange();
        var delegateKeyRange = delegate.getKeyRange();
        if (!inMemoryKeyRange.isPresent()) return delegateKeyRange;
        return delegateKeyRange.map(keyRange -> inMemoryKeyRange.get().union(keyRange))
                .or(() -> inMemoryKeyRange);
    }


    public Optional<SecondaryIndexEntry<K>> getFirst(K key) throws IllegalStateException, IOException {
        Optional<SecondaryIndexEntry<K>> firstFromInMemory = inMemory.getFirst(key);
        if (firstFromInMemory.isPresent()) return firstFromInMemory;
        else return delegate.getFirst(key);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> filter(Range<K> keyRange, Predicate<SecondaryIndexEntry<K>> predicate) throws IllegalStateException {
        return new MergeCursor<>(
                inMemory.filter(keyRange, predicate),
                delegate.filter(keyRange, predicate),
                SecondaryIndexEntry::getKey
        );
    }

    @Override
    public void updateEntry(SecondaryIndexEntry<K> newEntry, Predicate<SecondaryIndexEntry<K>> pred) throws IOException {
        if (!inMemory.updatedEntry(newEntry, pred)) {
            delegate.updateFirst(newEntry, pred);
        }
    }

    @Override
    public void insert(Iterator<SecondaryIndexEntry<K>> values, boolean ordered) throws IllegalStateException, IOException {
        if (ordered) delegate.insert(values, true);
        else {
            while (values.hasNext()) insert(values.next());
        }
    }

    @Override
    public void insert(SecondaryIndexEntry<K> entry) throws IllegalStateException, IOException {
        inMemory.insert(entry);
        if (inMemory.getSize() >= inMemorySize) {
            inMemory.flush(delegate);
        }
    }

    public void flush() throws IOException {
        inMemory.flush(delegate);
    }

    @Override
    public void close() throws IOException {
        if (delegate.isOpen()) {
            inMemory.flush(delegate);
        }
        delegate.close();
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }
}
