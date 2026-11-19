package de.umr.chronicledb.index.rtree.split;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.pages.RTreePage;
import de.umr.chronicledb.index.rtree.pages.RTreePageLimits;

import java.util.function.Function;

public interface RTreeSplit<Value> {

    /**
     * Splits a RTreePage into two by changing the state of the given page and initializing a new page
     * @param page The page that will be split
     * @param pl The pagelimit
     * @param keyFunc The function that maps a value to a rectangle
     * @return The new page resulting from the split
     */
    RTreePage<Value> split(RTreePage<Value> page, RTreePageLimits<Value> pl, Function<Value, NDRectangle> keyFunc);

}
