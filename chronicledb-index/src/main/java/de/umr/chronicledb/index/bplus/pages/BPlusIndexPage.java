package de.umr.chronicledb.index.bplus.pages;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;

import java.util.*;

public class BPlusIndexPage<Key extends Comparable<Key>, Value> extends BPlusPage<Key, Value> implements Iterable<KeyValue<Key,Long>> {

    private final List<KeyValue<Key,Long>> values = new ArrayList<>();

    public KeyValue<Key,Long> find(Key key) {
        for ( var li = values.listIterator(); li.hasNext(); ) {
            var result = li.next();
            if ( result.getKey().compareTo(key) >= 0 || !li.hasNext() )
                return result;
        }
        throw new IllegalStateException("Cannot search empty node.");
    }

    @Override
    public BPlusIndexPage<Key, Value> split() {
        var sl = values.subList(values.size()/2, values.size());
        BPlusIndexPage<Key, Value> result = new BPlusIndexPage<>();
        result.values.addAll(sl);
        sl.clear();
        return result;
    }

    @Override
    public void borrowFromRightNeighbor(BPlusPage<Key, Value> neighbor) {
        values.add(neighbor.asIndex().values.remove(0));
    }

    @Override
    public void mergeRightNeighbor(BPlusPage<Key, Value> neighbor) {
        values.addAll(neighbor.asIndex().values);
        neighbor.asIndex().values.clear();
        nextId = neighbor.nextId;
    }

    @Override
    public boolean isLeaf() {
        return false;
    }

    @Override
    public boolean underflows(BPlusPageLimits<Key,Value> pl) {
        return values.size() < pl.getMinIndexEntries();
    }

    @Override
    public boolean overflows(BPlusPageLimits<Key,Value> pl) {
        return values.size() > pl.getMaxIndexEntries();
    }

    @Override
    public boolean canBorrowElements(BPlusPageLimits<Key,Value> pl) {
        return values.size() > pl.getMinIndexEntries();
    }

    @Override
    public boolean isEmpty() {
        return values.isEmpty();
    }

    @Override
    public int getEntryCount() {
        return values.size();
    }

    @Override
    public String toString() {
        return "IndexNode [next=" + getNextId() + ", entries=" + values + "]";
    }

    @Override
    public Key getMaxKey(BPlusIndexValueDescription<Key, Value> vd) {
        return values.get(values.size()-1).getKey();
    }

    @Override
    public ListIterator<KeyValue<Key, Long>> iterator() {
        return values.listIterator();
    }

    public List<KeyValue<Key,Long>> getValues() {
        return values;
    }
}
