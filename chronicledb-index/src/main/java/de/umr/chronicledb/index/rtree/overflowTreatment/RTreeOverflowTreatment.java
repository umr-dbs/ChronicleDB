package de.umr.chronicledb.index.rtree.overflowTreatment;

import de.umr.chronicledb.index.rtree.RTreeConfig;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreePage;
import de.umr.chronicledb.index.rtree.pages.RTreePageLimits;
import de.umr.chronicledb.index.storage.ContainerStorage;

import java.io.IOException;

public abstract class RTreeOverflowTreatment<Value> {
    public enum OverflowTreatments {
        RStar,
        Normal
    }

    protected RTreeConfig<Value> config;
    protected RTreePageLimits<Value> pl;
    protected ContainerStorage<RTreePage<Value>> storage;
    protected AbstractRTree<Value> tree;

    public RTreeOverflowTreatment(RTreeConfig<Value> config, RTreePageLimits<Value> pl, ContainerStorage<RTreePage<Value>> storage, AbstractRTree<Value> tree) {
        this.config = config;
        this.pl = pl;
        this.storage = storage;
        this.tree = tree;
    }

    public static<Value> RTreeOverflowTreatment<Value> create(OverflowTreatments type, RTreeConfig<Value> config, RTreePageLimits<Value> pl, ContainerStorage<RTreePage<Value>> storage, AbstractRTree<Value> tree) {
        switch (type) {
            case RStar:
                return new RStarTreeOverflowTreatment<>(config, pl, storage, tree);
            case Normal:
                return new RTreeNormalOverflowTreatment<>(config, pl, storage, tree);
            default:
                throw new IllegalArgumentException("Provided overflow treatment doesn't exist");
        }
    }

    public abstract void setupNextTreatment();

    /**
     *
     * @param currentPage the current page on which the overflow occured
     * @param currentId the id of the currentPage
     * @param parentPage the parent page of the currentPage
     * @param level the level on which the currentPage is
     * @return <code>true</code> when the parentPage has been altered in the process of the treatment
     * @throws IOException on storage issues
     */
    public abstract boolean treatOverflow(RTreePage<Value> currentPage,
                                          Long currentId,
                                          RTreePage<Value> parentPage,
                                          int level) throws IOException;
}
