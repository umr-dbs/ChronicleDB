package de.umr.chronicledb.index.rtree.overflowTreatment;

import de.umr.chronicledb.index.rtree.RTreeConfig;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreePage;
import de.umr.chronicledb.index.rtree.pages.RTreePageLimits;
import de.umr.chronicledb.index.storage.ContainerStorage;

import java.io.IOException;

public class RTreeNormalOverflowTreatment<Value> extends RTreeOverflowTreatment<Value> {
    public RTreeNormalOverflowTreatment(RTreeConfig<Value> config, RTreePageLimits<Value> pl, ContainerStorage<RTreePage<Value>> storage, AbstractRTree<Value> tree) {
        super(config, pl, storage, tree);
    }

    @Override
    public void setupNextTreatment() {

    }

    @Override
    public boolean treatOverflow(RTreePage<Value> currentPage, Long currentId, RTreePage<Value> parentPage, int level) throws IOException {
        // Split the current page and add and attach the new page
        var newPage = config.getSplitter().split(currentPage, pl, config.getKeyFunc());
        long newId = storage.getContainer().reserve();
        storage.getBuffer().attach(newId, newPage, false).close();

        // Add new page to parent
        parentPage.asIndex().insert(newId, newPage.getRectangle().copy());
        parentPage.asIndex().updateEntry(currentId, currentPage.getRectangle().copy());
        return true;
    }
}
