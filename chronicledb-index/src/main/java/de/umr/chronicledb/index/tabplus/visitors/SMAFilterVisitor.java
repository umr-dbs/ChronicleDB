package de.umr.chronicledb.index.tabplus.visitors;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Visitor implementation for a key range bounded filter operation. This visitor
 * takes an additional predicate to prune data based on materialized aggregates.
 * @param <K> The index' key type.
 * @param <V> The index' value type.
 */
public class SMAFilterVisitor<K extends Comparable<K>,V> implements TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<K,V>, V, V> {

    /** The key-range */
    private final Range<K> keyRange;

    /** The key function */
    private final Function<V,K> keyFunc;

    /** The filter predicate */
    private final Predicate<V> elementFilter;

    /** The predicate applied to materialized aggregates */
    private final Predicate<AggregationValues<V>> smaFilter;

    /** Indicator whether to check the key-range or skip it */
    boolean skipKeyCheck = false;

    /**
     * Creates a new instance.
     * @param keyRange The key-range
     * @param keyFunc The key function
     * @param elementFilter The filter predicate
     * @param smaFilter The predicate applied to materialized aggregates
     */
    public SMAFilterVisitor(Range<K> keyRange, Function<V, K> keyFunc, Predicate<V> elementFilter, Predicate<AggregationValues<V>> smaFilter) {
        this.keyRange = keyRange;
        this.keyFunc = keyFunc;
        this.elementFilter = elementFilter;
        this.smaFilter = smaFilter;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<K, V> indexEntry, Mutable<V> result) {
        // If we are coming back here, go to next
        if ( move == Navigate.UP )
            return Navigate.NEXT;

        if ( !smaFilter.test(indexEntry.getAggregates()) )
            return Navigate.NEXT;

        else if ( keyRange.contains(indexEntry.getKeyRange()) ) {
            skipKeyCheck = true;
            return Navigate.DOWN;
        }
        else if ( indexEntry.getKeyRange().contains(keyRange) ) {
            skipKeyCheck = false;
            return Navigate.DOWN;
        }
        else if ( keyRange.isRightOf(indexEntry.getKeyRange()) ) {
            return Navigate.NEXT;
        }
        else if ( keyRange.overlaps(indexEntry.getKeyRange()) ) {
            skipKeyCheck = false;
            return Navigate.DOWN;
        }
        return Navigate.UP;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitElement(Navigate move, V element, Mutable<V> result) {
        if (skipKeyCheck) {
            if ( elementFilter.test(element) )
                result.set(element);
            return Navigate.NEXT;
        }

        K ek = keyFunc.apply(element);
        if ( keyRange.isLeftOf(ek) )
            return Navigate.TERMINATE;

        if ( keyRange.contains(ek) && elementFilter.test(element) )
            result.set(element);
        return Navigate.NEXT;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate illegalMove(Navigate requested, Mutable<V> result) {
        if ( requested == Navigate.NEXT )
            return Navigate.UP;
        else
            return Navigate.TERMINATE;
    }
}
