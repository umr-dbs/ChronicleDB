package de.umr.chronicledb.index.rtree.chooseSubtree;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreeIndexPage;

import java.util.function.Function;

public interface RTreeChooseSubtree<Value> {
    /**
     * Chooses the next subtree to go down the tree
     * @param tree the tree which is being navigated
     * @param page the current page from which we will go down another level
     * @param value the value that will eventually be inserted into the tree
     * @return the ID of the next page one level below the current one
     */
    Long chooseSubtree(AbstractRTree<Value> tree, RTreeIndexPage<Value> page, NDRectangle value, Function<Value, NDRectangle> keyFunc);
}
