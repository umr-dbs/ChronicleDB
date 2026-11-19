package de.umr.chronicledb.index.rtree.pages.entry;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;

import java.util.function.Function;

public abstract class RTreeEntry<Value> {

    /**
     * Gets the rectangle of the entry
     * @param keyFunc The key function of the tree which maps from Value to the Geometry
     * @return The geometry of the entry
     */
    public abstract NDRectangle getRectangle(Function<Value, NDRectangle> keyFunc);

    public abstract boolean isLeafEntry();

    public RTreeLeafEntry<Value> asLeafEntry() {
        return (RTreeLeafEntry<Value>) this;
    }

    public RTreeIndexEntry<Value> asIndexEntry() {
        return (RTreeIndexEntry<Value>) this;
    }
}
