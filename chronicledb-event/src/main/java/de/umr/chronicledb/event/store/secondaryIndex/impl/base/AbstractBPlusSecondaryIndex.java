package de.umr.chronicledb.event.store.secondaryIndex.impl.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.bplus.base.AbstractBPlusTree;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Predicate;

public abstract class AbstractBPlusSecondaryIndex<K extends Comparable<K>> implements SecondaryIndex<K> {

    private final AbstractBPlusTree<K, SecondaryIndexEntry<K>> delegate;

    protected AbstractBPlusSecondaryIndex(AbstractBPlusTree<K, SecondaryIndexEntry<K>> delegate) {
        this.delegate = delegate;
    }

    @Override
    public void close() throws IOException {
        delegate.close();
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }

    @Override
    public Optional<Range<K>> getKeyRange() {
        return delegate.getKeyRange();
    }

    @Override
    public void insert(SecondaryIndexEntry<K> kSecondaryIndexEntry) throws IOException, IllegalStateException {
        delegate.insert(kSecondaryIndexEntry);
    }

    @Override
    public void updateEntry(SecondaryIndexEntry<K> newValue, Predicate<SecondaryIndexEntry<K>> pred) throws IllegalStateException, IOException {
        delegate.updateFirst(newValue, pred);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> filter(Range<K> keyRange, Predicate<SecondaryIndexEntry<K>> predicate) throws IOException {
        return delegate.filter(keyRange, predicate);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> scan(Range<K> range) throws IllegalStateException, IOException {
        return delegate.scan(range);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> filter(Predicate<SecondaryIndexEntry<K>> predicate) throws IllegalStateException, IOException {
        return delegate.filter(predicate);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> get(K kKey) throws IllegalStateException, IOException {
        return delegate.get(kKey);
    }

    @Override
    public void insert(Iterator<SecondaryIndexEntry<K>> values, boolean ordered) throws IllegalStateException, IOException {
        delegate.insert(values, ordered);
    }

    @Override
    public Cursor<SecondaryIndexEntry<K>> scan() throws IllegalStateException, IOException {
        return delegate.scan();
    }

    @Override
    public Optional<SecondaryIndexEntry<K>> getFirst(K kKey) throws IllegalStateException, IOException {
        return delegate.getFirst(kKey);
    }
}
