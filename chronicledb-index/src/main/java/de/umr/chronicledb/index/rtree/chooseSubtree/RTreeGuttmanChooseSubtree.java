package de.umr.chronicledb.index.rtree.chooseSubtree;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreeIndexPage;

import java.util.function.Function;

public class RTreeGuttmanChooseSubtree<Value> implements RTreeChooseSubtree<Value> {

    @Override
    public Long chooseSubtree(AbstractRTree<Value> tree, RTreeIndexPage<Value> page, NDRectangle value, Function<Value, NDRectangle> keyFunc) {
        return page.findEntryMinimalExpand(value);
    }
}
