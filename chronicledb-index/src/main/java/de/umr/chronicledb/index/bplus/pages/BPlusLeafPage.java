package de.umr.chronicledb.index.bplus.pages;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;

import java.util.*;
import java.util.function.Predicate;

public class BPlusLeafPage<Key extends Comparable<Key>, Value> extends BPlusPage<Key, Value> implements Iterable<Value> {

    private final List<Value> values = new ArrayList<>();

    public BPlusLeafPage() {
    }

    public BPlusLeafPage(Value v) {
        values.add(v);
    }

    public Cursor<Value> filter(Predicate<Value> pred) {
        return new AbstractCursor<>() {
            final ListIterator<Value> iter = values.listIterator();

            @Override
            protected Optional<Value> computeNext()  {
                while ( iter.hasNext() ) {
                    var current = iter.next();
                    if ( pred.test(current) ) {
                        return Optional.of(current);
                    }
                }
                return Optional.empty();
            }

            @Override
            protected Optional<Value> doOpen() {
                return computeNext();
            }

            @Override
            protected void doClose() {
            }
        };
    }

    public Cursor<Value> filter(Range<Key> range, Predicate<Value> pred, BPlusIndexValueDescription<Key,Value> vd ) {

        return new AbstractCursor<>() {
            final ListIterator<Value> iter = values.listIterator();

            @Override
            protected Optional<Value> computeNext()  {
                while ( iter.hasNext() ) {
                    var current = iter.next();
                    if ( range.contains(vd.getKeyFunc().apply(current)) && pred.test(current) ) {
                        return Optional.of(current);
                    }
                }
                return Optional.empty();
            }

            @Override
            protected Optional<Value> doOpen() {
                return computeNext();
            }

            @Override
            protected void doClose()  {
            }
        };
    }

    public void insert(Value value, BPlusIndexValueDescription<Key,Value> vd) {
        final var kf = vd.getKeyFunc();
        final var key = kf.apply(value);

        var li = values.listIterator();
        while (li.hasNext()) {
            Value val = li.next();
            if ( kf.apply(val).compareTo(key) >= 0 ) {
                li.set(value);
                li.add(val);
                return;
            }
        }
        li.add(value);
    }

    public boolean update(Value newValue, Predicate<Value> pred, BPlusIndexValueDescription<Key, Value> vd, boolean updateAll) {
        final Key key = vd.getKeyFunc().apply(newValue);
        boolean result = false;
        for ( var li = values.listIterator(); li.hasNext(); ) {
            Value v = li.next();
            int cmp = vd.getKeyFunc().apply(v).compareTo(key);
            if ( cmp == 0 && pred.test(v) ) {
                li.set(newValue);
                result = true;
                if (!updateAll) break;
            }
            else if ( cmp > 0 )
                break;
        }
        return result;
    }

    public BPlusLeafPage<Key, Value> split() {
        BPlusLeafPage<Key, Value> result = new BPlusLeafPage<>();
        var vSub = values.subList(values.size() / 2, values.size());
        result.values.addAll(vSub);
        vSub.clear();
        return result;
    }

    public boolean remove(Key key, Predicate<Value> pred, BPlusIndexValueDescription<Key, Value> vd, boolean removeAll) throws NoSuchElementException {
        boolean result = false;
        for ( var li = values.listIterator(); li.hasNext(); ) {
            Value v = li.next();
            int cmp = vd.getKeyFunc().apply(v).compareTo(key);
            if ( cmp == 0 && pred.test(v) ) {
                li.remove();
                result = true;
                if (!removeAll) break;
            }
            else if ( cmp > 0 )
                break;
        }
        return result;
    }

    public void borrowFromRightNeighbor(BPlusPage<Key, Value> neighbor) {
        values.add(neighbor.asLeaf().values.remove(0));
    }

    public void mergeRightNeighbor(BPlusPage<Key, Value> neighbor) {
        values.addAll(neighbor.asLeaf().values);
        neighbor.asLeaf().values.clear();
        nextId = neighbor.nextId;
    }

    @Override
    public boolean underflows(BPlusPageLimits<Key,Value> pl) {
        return values.size() < pl.getMinLeafEntries();
    }

    @Override
    public boolean overflows(BPlusPageLimits<Key,Value> pl) {
        return values.size() > pl.getMaxLeafEntries();
    }

    @Override
    public boolean canBorrowElements(BPlusPageLimits<Key,Value> pl) {
        return values.size() > pl.getMinLeafEntries();
    }

    @Override
    public Key getMaxKey(BPlusIndexValueDescription<Key,Value> vd) {
        return vd.getKeyFunc().apply(values.get(values.size()-1));
    }

    @Override
    public boolean isEmpty() {
        return values.isEmpty();
    }

    @Override
    public boolean isLeaf() {
        return true;
    }

    @Override
    public int getEntryCount() {
        return values.size();
    }

    @Override
    public String toString() {
        return "LeafNode [next=" + getNextId() + ", values=" + values + "]";
    }

    @Override
    public Iterator<Value> iterator() {
        return values.iterator();
    }

    public List<Value> getValues() {
        return values;
    }
}
