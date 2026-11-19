package de.umr.chronicledb.index.rtree.chooseSubtree;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreeIndexPage;

import java.io.IOException;
import java.util.function.Function;

public class RStarTreeChooseSubtree<Value> implements RTreeChooseSubtree<Value> {

    @Override
    public Long chooseSubtree(AbstractRTree<Value> tree, RTreeIndexPage<Value> page, NDRectangle value, Function<Value, NDRectangle> keyFunc) {
        var randomChild = page.getValues().iterator().next().getValue();
        try {
            var childPage = tree.getReadOnlyPageByID(randomChild);
            if (childPage.isLeaf()) {
                return page.findEntryMinimalOverlapExpand(value);
            } else {
                return page.findEntryMinimalExpand(value);
            }
        } catch (IOException e) {
            throw new RuntimeException("ID doesn't exist", e);
        }
    }
}
