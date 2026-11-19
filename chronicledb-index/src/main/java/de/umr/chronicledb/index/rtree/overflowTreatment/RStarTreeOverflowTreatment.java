package de.umr.chronicledb.index.rtree.overflowTreatment;

import de.umr.chronicledb.index.rtree.RTreeConfig;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreePage;
import de.umr.chronicledb.index.rtree.pages.RTreePageLimits;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;
import de.umr.chronicledb.index.storage.ContainerStorage;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class RStarTreeOverflowTreatment<Value> extends RTreeOverflowTreatment<Value> {
    private Set<Integer> levelReinserted;
    private static final double p = 0.3;

    private int overflowCounter = 0;

    public RStarTreeOverflowTreatment(RTreeConfig<Value> config, RTreePageLimits<Value> pl, ContainerStorage<RTreePage<Value>> storage, AbstractRTree<Value> tree) {
        super(config, pl, storage, tree);
    }

    private void reinsert(AbstractRTree<Value> tree, ContainerStorage<RTreePage<Value>> storage, Collection<RTreeEntry<Value>> entries) throws IOException {
        boolean isLeaf = entries.stream().findFirst().orElseThrow().isLeafEntry();
        if (isLeaf) {
            for (var entry : entries) {
                tree.insert(entry.asLeafEntry().getValue());
            }
        } else {
            for (var entry : entries) {
                var pageBuffer = storage.getBuffer().getReadOnlyInstance(entry.asIndexEntry().getId()).orElseThrow();
                var temp = pageBuffer.getValue();
                pageBuffer.close();
                reinsert(tree, storage, temp.getEntries());
            }
        }
    }

    @Override
    public void setupNextTreatment() {
        if(overflowCounter == 0)
            levelReinserted = new HashSet<>();
    }

    @Override
    public boolean treatOverflow(RTreePage<Value> currentPage, Long currentId, RTreePage<Value> parentPage, int level) throws IOException {
        overflowCounter++;
        if (levelReinserted.contains(level)) {
            // Split the current page and add and attach the new page
            var newPage = config.getSplitter().split(currentPage, pl, config.getKeyFunc());
            long newId = storage.getContainer().reserve();
            storage.getBuffer().attach(newId, newPage, false).close();

            // Add new page to parent
            parentPage.asIndex().insert(newId, newPage.getRectangle().copy());
            parentPage.asIndex().updateEntry(currentId, currentPage.getRectangle().copy());
        } else {
            levelReinserted.add(level);
            var boundingMiddle = currentPage.getRectangle().getMiddlePoint();
            var allEntries = currentPage.getEntries();
            int minEntries = currentPage.isLeaf() ? pl.getMinLeafEntries() : pl.getMinIndexEntries();

            // Some entries will be reinserted
            var entriesForReinsert= allEntries
                    .stream()
                    .sorted(Comparator.comparingDouble(x -> x.getRectangle(config.getKeyFunc()).getMiddlePoint().distanceToND(boundingMiddle)))
                    .limit((long) Math.max(minEntries, Math.ceil(p * currentPage.getEntryCount())))
                    .collect(Collectors.toList());

            // The remaining entries stay in the page
            currentPage.clear();
            allEntries.stream()
                    .filter(x -> !entriesForReinsert.contains(x))
                    .forEach(x -> currentPage.insert(x, config.getKeyFunc()));

            // Actual reinsertion has to happen after the current page gets cleared otherwise entries might get lost
            reinsert(tree, storage, entriesForReinsert);

            parentPage.asIndex().updateEntry(currentId, currentPage.getRectangle().copy());
        }
        overflowCounter--;
        return true;
    }
}
