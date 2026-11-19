package de.umr.chronicledb.index.rtree.pages;

import de.umr.chronicledb.index.rtree.ndgeometry.NDCoordinate;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;

import java.util.Collection;
import java.util.function.Function;

public abstract class RTreePage<Value> {

    protected NDRectangle rectangle;
    protected NDCoordinate center = null;

    public RTreeLeafPage<Value> asLeaf() {
        return (RTreeLeafPage<Value>) this;
    }

    public RTreeIndexPage<Value> asIndex() {
        return (RTreeIndexPage<Value>) this;
    }

    public NDRectangle getRectangle() {
        return rectangle;
    }


    public void setRectangle(NDRectangle rect) {
        rectangle = rect;
    }

    public abstract Collection<RTreeEntry<Value>> getEntries();

    public void insert(RTreeEntry<Value> entry, Function<Value, NDRectangle> keyFunc) {
        if(this.getRectangle() == null)
            setRectangle(entry.getRectangle(keyFunc).copy());
        if (isLeaf() && entry.isLeafEntry()) {
            this.asLeaf().insert(entry.asLeafEntry().getValue(), entry.getRectangle(keyFunc));
        } else if (!isLeaf() && !entry.isLeafEntry()) {
            this.asIndex().insert(entry.asIndexEntry().getId(), entry.getRectangle(keyFunc));
        }
    }

    public RTreePage<Value> createPendant() {
        return isLeaf() ? new RTreeLeafPage<>() : new RTreeIndexPage<>();
    }

    /**
     * Clears the page of all entries and nullifies the rectangle as it becomes invalid
     */
    public abstract void clear();

    /**
     * @return True if the page in question is a leaf page
     */
    public abstract boolean isLeaf();

    /**
     * @return The number of entries in the given page
     */
    public abstract int getEntryCount();

    /**
     * @param pl The page limits
     * @return <code>true</code> if this node has less than the specified maximum of
     * entries, <code>false</code> otherwise.
     */
    public abstract boolean underflows(RTreePageLimits<Value> pl);

    /**
     * @param pl The page limits
     * @return <code>true</code> if this node has more than the specified maximum of
     * entries, <code>false</code> otherwise.
     */
    public abstract boolean overflows(RTreePageLimits<Value> pl);

    public void initializeCenter(){
        if (rectangle != null)
            this.center = this.getRectangle().getCenterCoordinate();
    }

    public void setCenter(NDCoordinate center){
            this.center = center;
    }

    public NDCoordinate getCenter(){
        return center != null ? center : null;
    }

    public void clearCenter(){
        this.center = null;
    }
}
