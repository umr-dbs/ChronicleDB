package de.umr.chronicledb.event.store.secondaryIndex.impl.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.OrderedIndex;

import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public abstract class AbstractTreeMapSecondaryIndex<Key extends Comparable<Key>> implements SecondaryIndex<Key> {
    private final TreeMap<Key, List<SecondaryIndexEntry<Key>>> values = new TreeMap<>();
    private int size = 0;

    public int getSize() {
        return size;
    }

    public void clear() {
        size = 0;
        values.clear();
    }

    @Override
    public Optional<Range<Key>> getKeyRange() {
        return values.isEmpty() ?
                Optional.empty() :
                Optional.of(new Range<>(values.firstKey(), values.lastKey(), true, true));
    }

    @Override
    public Cursor<SecondaryIndexEntry<Key>> filter(Range<Key> keyRange, Predicate<SecondaryIndexEntry<Key>> predicate) throws IllegalStateException {
        return Cursor.wrap(rangeSnapshot(keyRange).stream().filter(predicate).iterator());
    }

    protected List<SecondaryIndexEntry<Key>> rangeSnapshot(Range<Key> keyRange) {
        return  values.subMap(
                        keyRange.getLower(),
                        keyRange.isLowerInclusive(),
                        keyRange.getUpper(),
                        keyRange.isUpperInclusive()
                )
                .values()
                .stream()
                .flatMap(List::stream)
                .collect(Collectors.toList());
    }

    @Override
    public void updateEntry(SecondaryIndexEntry<Key> newEntry, Predicate<SecondaryIndexEntry<Key>> pred) {
        updatedEntry(newEntry, pred);
    }

    public boolean updatedEntry(SecondaryIndexEntry<Key> newEntry, Predicate<SecondaryIndexEntry<Key>> pred) {
        Key key = newEntry.getKey();
        List<SecondaryIndexEntry<Key>> values = this.values.get(key);
        if (values != null) {
            ListIterator<SecondaryIndexEntry<Key>> iterator = values.listIterator();
            while (iterator.hasNext()) {
                if (pred.test(iterator.next())) {
                    iterator.set(newEntry);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void insert(SecondaryIndexEntry<Key> entry) throws IllegalStateException {
        values.compute(entry.getKey(), (k, value) -> {
            if (value == null){
                value = new ArrayList<>();
            }
            value.add(entry);
            ++size;
            return value;
        });
    }

    @Override
    public void close() {

    }

    @Override
    public boolean isOpen() {
        return true;
    }

    public void flush(OrderedIndex<Key, SecondaryIndexEntry<Key>> delegate) throws IOException {
        delegate.insert(values.values().stream().flatMap(List::stream).iterator(), true);
        clear();
    }
}
