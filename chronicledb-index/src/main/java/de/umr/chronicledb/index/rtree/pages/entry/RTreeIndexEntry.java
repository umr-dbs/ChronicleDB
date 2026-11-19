package de.umr.chronicledb.index.rtree.pages.entry;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;

import java.util.function.Function;

public class RTreeIndexEntry<Value> extends RTreeEntry<Value> {

    private NDRectangle rectangle;
    private Long id;

    public RTreeIndexEntry(NDRectangle rectangle, Long id) {
        this.rectangle = rectangle;
        this.id = id;
    }

    public void setRectangle(NDRectangle rectangle) {
        this.rectangle = rectangle;
    }

    public Long getId() {
        return id;
    }

    public NDRectangle getRectangle() {
        return rectangle;
    }

    @Override
    public NDRectangle getRectangle(Function<Value, NDRectangle> keyFunc) {
        return rectangle;
    }

    @Override
    public boolean isLeafEntry() {
        return false;
    }
}
