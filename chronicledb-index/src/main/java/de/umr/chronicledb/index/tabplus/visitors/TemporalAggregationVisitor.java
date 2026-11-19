package de.umr.chronicledb.index.tabplus.visitors;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Visitor implementation for temporal aggregation queries.
 * @param <K> The index' key type.
 * @param <V> The index' value type.
 */
public class TemporalAggregationVisitor<K extends Comparable<K>,V> implements TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<K,V>, V, AggregationValues<V>> {

    /** The key-range */
    private final Range<K> keyRange;

    /** The key function */
    private final Function<V,K> keyFunc;

    /** The aggregation config */
    private final AggregationConfig<V> cfg;

    /** List of collected leaf values */
    private final List<V> leafValues = new ArrayList<>();

    /** The aggregate accumulator */
    private AggregationValues<V> accum;

    /**
     * Creates a new instance.
     * @param keyRange The key range
     * @param vdesc The index value description
     */
    public TemporalAggregationVisitor(Range<K> keyRange, TABPlusIndexValueDescription<K,V> vdesc) {
        this.keyRange = keyRange;
        this.keyFunc = vdesc.getKeyFunc();
        this.cfg = vdesc.getAggregationConfig();
        this.accum = vdesc.getAggregationConfig().empty();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<K, V> indexEntry, Mutable<AggregationValues<V>> result) {
        if ( move == Navigate.UP )
            return Navigate.NEXT;
        else if ( keyRange.contains(indexEntry.getKeyRange()) ) {
            accum = accum.merge(indexEntry.getAggregates());
            return Navigate.NEXT;
        }
        else if ( indexEntry.getKeyRange().contains(keyRange) ) {
            return Navigate.DOWN;
        }
        else if ( keyRange.isRightOf(indexEntry.getKeyRange()) ) {
            return Navigate.NEXT;
        }
        else if ( keyRange.overlaps(indexEntry.getKeyRange()) ) {
            return Navigate.DOWN;
        }
        return Navigate.UP;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitElement(Navigate move, V element, Mutable<AggregationValues<V>> result) {
        K ek = keyFunc.apply(element);
        if ( keyRange.isRightOf(ek) )
            return Navigate.NEXT;
        else if ( keyRange.isLeftOf(ek) )
            return Navigate.UP;

        leafValues.add(element);
        return Navigate.NEXT;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate illegalMove(Navigate requested, Mutable<AggregationValues<V>> result) {
        if (requested == Navigate.NEXT)
            return Navigate.UP;
        else {
            if (!leafValues.isEmpty())
                accum = accum.merge(cfg.applyAll(leafValues.iterator()));
            result.set(accum);
            return Navigate.TERMINATE;
        }
    }
}
