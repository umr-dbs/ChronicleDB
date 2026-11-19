package de.umr.chronicledb.index.rtree.chooseSubtree;

import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.pages.RTreeIndexPage;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeIndexEntry;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class RStarRevisedChooseSubtree<Value> implements RTreeChooseSubtree<Value> {
    // Some values are kept as class fields to allow for functions to take the same parameters
    // and to change the same state that they do in the original.
    // Since the class is only instantiated once, these fields theoretically persist over different
    // chooseSubtree calls, but their existing values don't influence the outcome as they are either
    // set immediately before they are read like `omega` or they are only read when they were set beforehand
    // like `c`.
    private Set<Integer> cand;
    private boolean success;
    private int idx;
    private int idxLimit;
    private double[] deltaOvlp;
    private NDRectangle omega;
    private List<RTreeIndexEntry<Value>> orderedEntries;


    @Override
    public Long chooseSubtree(AbstractRTree<Value> tree, RTreeIndexPage<Value> page, NDRectangle value, Function<Value, NDRectangle> keyFunc) {
        omega = value;
        int k = page.getEntries().size();
        var cov = page.getEntries().stream()
                .filter(x -> {
                    var intersect = x.getRectangle(keyFunc).intersect(omega);
                    return intersect != null && intersect.compareTo(omega) == 0;
                })
                .map(RTreeEntry::asIndexEntry)
                .collect(Collectors.toSet());

        if (!cov.isEmpty()) {
            if (cov.stream().anyMatch(x -> vol(x.getRectangle()) == 0)) {
                return argmin(cov, x -> perim(x.getRectangle())).getId();
            } else {
                return argmin(cov, x -> vol(x.getRectangle())).getId();
            }
        }

        // the list is of course zero-indexed as opposed to the rest of the code complies to the paper
        orderedEntries = page.getEntries().stream()
                .map(RTreeEntry::asIndexEntry)
                .sorted(Comparator.comparingDouble(x -> x.getRectangle().getPotentialPerimExpand(omega)))
                .collect(Collectors.toList());
        //int k = E.size();

        if (deltaOverlap(this::perim, 1, 1, k) == 0) {
            return orderedEntries.get(0).getId();
        } else {
            idxLimit = argmaxDeltaOverlap(x -> deltaOverlap(this::perim, 1, x));
            // Consider only the first p entries in the remaining steps
            orderedEntries = orderedEntries.stream().limit(idxLimit).collect(Collectors.toList());
            deltaOvlp = new double[idxLimit + 1]; // "one-indexed" ie deltaOvlp[0] not used to keep it closest to the paper
            cand = new HashSet<>();
            success = false;

            if (orderedEntries.stream().anyMatch(x -> {
                NDRectangle rec = x.getRectangle().copy();
                rec.reshapeRectangle(omega);
                return vol(rec) == 0;
            })) {
                checkComp(1, this::perim);
            } else{
                checkComp(1, this::vol);
            }

            if (success) {
                return orderedEntries.get(idx - 1).getId();
            } else {
                int idx = argmin(cand, x -> deltaOvlp[x]);
                return orderedEntries.get(idx - 1).getId();
            }
        }
    }

    private void checkComp(int t, Function<NDRectangle, Double> f) {
        cand.add(t);
        deltaOvlp[t] = 0;
        for (int j = 1; j <= idxLimit; j++) {
            if (j == t) continue;
            double temp = deltaOverlap(f, t, j);
            deltaOvlp[t] += temp;
            if (temp != 0 && !cand.contains(j)) {
                checkComp(j, f);
                if (success) {
                    break;
                }
            }
        }
        if (deltaOvlp[t] == 0) {
            idx = t;
            success = true;
        }
    }

    private double deltaOverlap(Function<NDRectangle, Double> f, int t, int p, int q) {
        double result = 0;
        for (int j = p; j <= q; j++) {
            if (j != t) {
                result += deltaOverlap(f, t, j);
            }
        }
        return result;
    }

    private double deltaOverlap(Function<NDRectangle, Double> f, int t, int j) {
        var mbb = orderedEntries.get(t - 1).getRectangle().copy();
        mbb.reshapeRectangle(omega);
        var after = mbb.intersect(orderedEntries.get(j - 1).getRectangle());
        var before = orderedEntries.get(t - 1).getRectangle().intersect(orderedEntries.get(j - 1).getRectangle());
        return f.apply(after) - f.apply(before);
    }

    static private <E> E argmin(Collection<E> entries, Function<E, Double> f) {
        return entries.stream().min(Comparator.comparingDouble(f::apply)).orElseThrow();
    }

    private int argmaxDeltaOverlap(Function<Integer, Double> f){
        for(int i = orderedEntries.size()-1; i >= 1; i--){
            if(f.apply(i+1) > 0)
                return i+1;
        }
        return 2;
    }

    private double vol(NDRectangle entry) {
        // when the intersection of not-overlapping rectangles has been calculated, the result ist null
        return entry == null ? 0 : entry.getArea();
    }

    private double perim(NDRectangle entry) {
        return entry == null ? 0 : entry.getPerim();
    }
}
