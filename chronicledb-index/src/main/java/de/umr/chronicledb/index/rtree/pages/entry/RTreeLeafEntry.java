package de.umr.chronicledb.index.rtree.pages.entry;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;

import java.util.function.Function;

public class RTreeLeafEntry<Value> extends RTreeEntry<Value> {

    private final Value value;

    public RTreeLeafEntry(Value value) {
        this.value = value;
    }

    public Value getValue() {
        return value;
    }

    @Override
    public NDRectangle getRectangle(Function<Value, NDRectangle> keyFunc) {
        return keyFunc.apply(value);
    }

    @Override
    public boolean isLeafEntry() {
        return true;
    }
}
