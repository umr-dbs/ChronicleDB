package de.umr.chronicledb.index.rtree.pages;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeLeafEntry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class RTreeLeafPage<Value> extends RTreePage<Value> implements Iterable<Value> {

    private final Collection<RTreeLeafEntry<Value>> values = new ArrayList<>();

    public Collection<Value> getValues() {
        return values.stream().map(RTreeLeafEntry::getValue).collect(Collectors.toList());
    }

    public void insert(Value value, NDRectangle rectangle) {
        if(this.getRectangle() == null)
            setRectangle(rectangle.copy());
        values.add(new RTreeLeafEntry<>(value));
        this.rectangle.reshapeRectangle(rectangle);
    }

    @Override
    public Collection<RTreeEntry<Value>> getEntries() {
        return new ArrayList<>(values);
    }

    @Override
    public void clear() {
        values.clear();
        rectangle = null;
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
    public Iterator<Value> iterator() {
        return getValues().iterator();
    }

    @Override
    public boolean underflows(RTreePageLimits<Value> pl) {
        return pl.getMinLeafEntries() > values.size();
    }

    @Override
    public boolean overflows(RTreePageLimits<Value> pl) {
        return pl.getMaxLeafEntries() < values.size();
    }


    public boolean deleteEntrySingle(NDRectangle rec, Function<Value, NDRectangle> keyFunc) {
        RTreeLeafEntry<Value> toRemove = null;
        for (RTreeEntry<Value> next : values) {
            if (next.getRectangle(keyFunc).compareTo(rec) == 0) {
                toRemove = next.asLeafEntry();
                break;
            }
        }
        return toRemove != null && values.remove(toRemove);
    }

    public boolean deleteEntry(NDRectangle rectangle, Predicate<Value> pred, Function<Value, NDRectangle> func){
        return values.removeIf(x -> rectangle.overlaps(x.getRectangle(func)) && pred.test(x.getValue()));
    }

}
