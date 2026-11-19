package de.umr.chronicledb.index.rtree.split;

import de.umr.chronicledb.index.rtree.ndgeometry.NDCoordinate;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.pages.*;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

public class RStarRevisedSplit<Value> implements RTreeSplit<Value> {

    Function<Value, NDRectangle> keyFunc = null;
    double minEntries = 0;
    double maxEntries = 0;
    //split candidate left side + dimensions + low/high side
    private NDRectangle[][][] fid = null;

    //split candidates right side + dimensions + low/high side
    private NDRectangle[][][] sid = null;

    private int splitAxisA = 0;
    private boolean orderLowSide = true;

    private boolean usePerimeter = false;

    private int dim = 0;

    List<RTreeEntry<Value>> entries = new ArrayList<>();
    double[] asym = null;
    double perimMax = 0;


    /**
     * splits the page according to R-star revised algorithm
     *
     * @param page    The page that will be split
     * @param pl      The page limit
     * @param keyFunc The function that maps a value to a rectangle
     * @return the new page
     */
    @Override
    public RTreePage<Value> split(RTreePage<Value> page, RTreePageLimits<Value> pl, Function<Value, NDRectangle> keyFunc) {

        this.minEntries = page.isLeaf() ? pl.getMinLeafEntries() : pl.getMinIndexEntries();
        this.maxEntries = page.isLeaf() ? pl.getMaxLeafEntries() : pl.getMaxIndexEntries();
        this.keyFunc = keyFunc;

        LinkedList<Collection<RTreeEntry<Value>>> groups = page.isLeaf() ?
                splitLeafPage(page, keyFunc, pl) : splitIndexPage(page);
        RTreePage<Value> newPage = page.isLeaf() ? new RTreeLeafPage<>() : new RTreeIndexPage<>();
        page.clear();

        groups.getFirst().forEach(x -> page.insert(x, keyFunc));
        groups.getLast().forEach(x -> newPage.insert(x, keyFunc));

        page.initializeCenter();
        newPage.initializeCenter();
        return newPage;
    }


    /**
     * Orders entries with respect of the dimension, if two lower sides are equal then ordered with respect of upper side
     *
     * @param entries the entries that shall be ordered
     * @param keyFunc the key function
     * @param d       the dimension
     * @param lowSide set true if entries should be ordered regarding the low side of the corresponding rectangle and false if use high side
     */
    private void orderEntriesDimension(List<RTreeEntry<Value>> entries, Function<Value, NDRectangle> keyFunc, int d, boolean lowSide) {
        if (entries.isEmpty() || entries.iterator().next().getRectangle(keyFunc).getDimension() <= d)
            throw new IllegalArgumentException("Page does not contain entries");
        BiFunction<RTreeEntry<Value>, RTreeEntry<Value>, Integer> compareFunction = (entry1, entry2) -> lowSide ?
                Double.compare(entry1.getRectangle(keyFunc).getLowerSide(d), entry2.getRectangle(keyFunc).getLowerSide(d)) :
                Double.compare(entry1.getRectangle(keyFunc).getUpperSide(d), entry2.getRectangle(keyFunc).getUpperSide(d));
        entries.sort(compareFunction::apply);
    }


    private LinkedList<Collection<RTreeEntry<Value>>> divideEntries(List<RTreeEntry<Value>> entries, int splitIndex) {
        Collection<RTreeEntry<Value>> group1 = entries.subList(0, splitIndex);
        Collection<RTreeEntry<Value>> group2 = entries.subList(splitIndex, entries.size());
        LinkedList<Collection<RTreeEntry<Value>>> returnList = new LinkedList<>();
        returnList.add(group1);
        returnList.add(group2);
        return returnList;
    }

    private LinkedList<Collection<RTreeEntry<Value>>> splitLeafPage(RTreePage<Value> page, Function<Value, NDRectangle> keyFunc, RTreePageLimits<Value> pl) {
        createAllSplitCandidates(page);
        setupAsymAndPerimMax(page);
        computeSplitAxisALeafSplit();
        this.usePerimeter = false;
        double min = Double.POSITIVE_INFINITY;
        boolean axisOrder = true;
        int splitIndex = (int) minEntries;
        for (int l = 0; l < 2; l++) {
            this.orderLowSide = l == 0;
            if (l == 0 && isUsePerimeter()) {
                this.usePerimeter = true;
            }
            if (l == 1 && !usePerimeter && isUsePerimeter()) {
                l = 0;
                this.orderLowSide = true;
                this.usePerimeter = true;
                min = Double.POSITIVE_INFINITY;
            }
            for (double i = minEntries; i <= maxEntries - minEntries + 1; i++) {
                double val = w(i);
                if (val < min) {
                    min = val;
                    splitIndex = (int) i;
                    axisOrder = l == 0;
                }
            }
        }
        orderEntriesDimension(entries, keyFunc, splitAxisA, axisOrder);
        return divideEntries(entries, splitIndex);
    }

    private void createAllSplitCandidates(RTreePage<Value> page) {

        this.dim = page.getRectangle().getDimension();
        fid = new NDRectangle[2][dim][(int) (maxEntries + 2 - 2 * minEntries)];
        sid = new NDRectangle[2][dim][(int) (maxEntries + 2 - 2 * minEntries)];

        this.entries = new ArrayList<>(page.getEntries());

        for (int l = 0; l < 2; l++) {
            for (int d = 0; d < dim; d++) {
                orderEntriesDimension(entries, keyFunc, d, l == 0);
                NDRectangle fMBB = entries.get(0).getRectangle(keyFunc).copy();
                NDRectangle sMBB = entries.get(entries.size() - 1).getRectangle(keyFunc).copy();
                for (int k = 1; k < maxEntries - minEntries + 1; k++) {
                    fMBB.reshapeRectangle(entries.get(k).getRectangle(keyFunc));
                    sMBB.reshapeRectangle(entries.get(entries.size() - 1 - k).getRectangle(keyFunc));
                    if (k >= minEntries - 1) {
                        fid[l][d][(int) (k - minEntries + 1)] = fMBB.copy();
                        sid[l][d][(int) (maxEntries - minEntries - k)] = sMBB.copy();
                    }
                }
            }
        }
    }

    private void computeSplitAxisALeafSplit() {
        double min = Double.POSITIVE_INFINITY;
        for (int d = 0; d < dim; d++) {
            //Split candidates
            double sum = 0;
            for (int i = 0; i < fid[0][0].length; i++) {
                sum += fid[0][d][i].getPerim() + sid[0][d][i].getPerim() + fid[1][d][i].getPerim() + sid[1][d][i].getPerim();
            }
            if (sum < min) {
                min = sum;
                this.splitAxisA = d;
            }
        }
    }

    private void setupAsymAndPerimMax(RTreePage<Value> page) {
        this.asym = new double[dim];
        NDRectangle mBBN = page.getRectangle();
        NDCoordinate oBox = page.getCenter();
        for (int d = 0; d < dim; d++) {
            if (page.getCenter() == null) {
                asym[d] = 0;
                continue;
            }
            double length = Math.abs(mBBN.getCoordinates()[0].getOrdinate(d) - mBBN.getCoordinates()[1].getOrdinate(d));
            asym[d] = 2d * (mBBN.getCenterCoordinate().getOrdinate(d) - oBox.getOrdinate(d)) / length;
        }
        double lambdaMin = Double.POSITIVE_INFINITY;
        double sum = 0;
        for (int d = 0; d < dim; d++) {
            double length = Math.abs(mBBN.getCoordinates()[0].getOrdinate(d) - mBBN.getCoordinates()[1].getOrdinate(d));
            if (length < lambdaMin)
                lambdaMin = length;
            sum += length;
        }
        this.perimMax = 2d * sum - lambdaMin;
    }

    private double wf(double i) {
        double s = 0.5d;
        double mu = (1d - (2d * minEntries) / (maxEntries + 1)) * asym[splitAxisA];
        double sigma = s * (1d + Math.abs(mu));
        double y1 = Math.exp(-1d / Math.pow(s, 2d));
        double ys = 1d / (1d - y1);
        double xi = ((2d * i) / (maxEntries + 1d)) - 1d;
        double power = Math.pow((xi - mu) / sigma, 2d);
        return ys * (Math.exp(-1d * power) - y1);
    }

    private double wg(double i, boolean ovlpFree) {
        NDRectangle f = fid[orderLowSide ? 0 : 1][splitAxisA][(int) i - (int) minEntries];
        NDRectangle s = sid[orderLowSide ? 0 : 1][splitAxisA][(int) i - (int) minEntries];
        if (ovlpFree) {
            return f.getPerim() + s.getPerim() - perimMax;
        }
        return usePerimeter ? f.intersect(s).getPerim() : f.intersect(s).getArea();
    }

    private double w(double i) {
        NDRectangle f = fid[orderLowSide ? 0 : 1][splitAxisA][(int) i - (int) minEntries];
        NDRectangle s = sid[orderLowSide ? 0 : 1][splitAxisA][(int) i - (int) minEntries];
        NDRectangle intersection = f.intersect(s);
        double ovlp = intersection == null ? 0 : (usePerimeter ? intersection.getPerim() : intersection.getArea());
        boolean ovlpFree = ovlp == 0;
        double wgVal = wg(i, ovlpFree);
        double wfVal = wf(i);
        return ovlpFree ? wgVal * wfVal : wgVal / wfVal;
    }

    private LinkedList<Collection<RTreeEntry<Value>>> splitIndexPage(RTreePage<Value> page) {
        createAllSplitCandidates(page);
        setupAsymAndPerimMax(page);
        double min = Double.POSITIVE_INFINITY;
        int splitIndex = (int) minEntries;
        boolean lowSide = true;
        int splitAxis = 0;
        this.usePerimeter = false;
        for (int l = 0; l < 2; l++) {
            for (int d = 0; d < dim; d++) {
                this.orderLowSide = l == 0;
                this.splitAxisA = d;
                if (d == 0 && l == 0 && isUsePerimeter()) {
                    this.usePerimeter = true;
                }
                if ((d != 0 || l != 0) && !usePerimeter && isUsePerimeter()) {
                    l = 0;
                    d = 0;
                    this.usePerimeter = true;
                    this.splitAxisA = 0;
                    this.orderLowSide = true;
                    min = Double.POSITIVE_INFINITY;
                }
                for (double i = minEntries; i <= maxEntries + 1 - minEntries; i++) {
                    double val = w(i);
                    if (val < min) {
                        min = val;
                        splitIndex = (int) i;
                        lowSide = l == 0;
                        splitAxis = d;
                    }
                }
            }
        }
        orderEntriesDimension(entries, keyFunc, splitAxis, lowSide);
        return divideEntries(entries, splitIndex);
    }

    private boolean isUsePerimeter() {
        NDRectangle f = fid[orderLowSide ? 0 : 1][splitAxisA][0];
        NDRectangle s = sid[orderLowSide ? 0 : 1][splitAxisA][sid[0][0].length - 1];
        return f.getArea() == 0 || s.getArea() == 0;
    }
}

