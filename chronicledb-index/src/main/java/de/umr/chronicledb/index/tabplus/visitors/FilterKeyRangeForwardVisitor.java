package de.umr.chronicledb.index.tabplus.visitors;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexForwardVisitor;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Visitor implementation for a key range bounded filter operation.
 * @param <K> The index' key type.
 * @param <V> The index' value type.
 */
public class FilterKeyRangeForwardVisitor<K extends Comparable<K>,V> implements TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<K,V>, K, V, V> {

    /** The key-range */
    private final Range<K> keyRange;

    /** The key function */
    private final Function<V,K> keyFunc;

    /** The filter predicate */
    private final Predicate<V> predicate;

    /** Indicator whether to check the key-range or skip it */
    boolean skipKeyCheeck = false;

    /**
     * Creates a new instance
     * @param keyRange The key range.
     * @param keyFunc The key function.
     * @param predicate The filter predicate.
     */
    public FilterKeyRangeForwardVisitor(Range<K> keyRange, Function<V, K> keyFunc, Predicate<V> predicate) {
        this.keyRange = keyRange;
        this.keyFunc = keyFunc;
        this.predicate = predicate;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<K, V> ie, Mutable<V> result) {
        if ( ie.getKeyRange().isLeftOf(keyRange) )
            return Navigate.NEXT;
        return Navigate.DOWN;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitElement(Navigate move, V element, Mutable<V> result) {
        if ( skipKeyCheeck ) {
            if (predicate.test(element))
                result.set(element);
            return Navigate.NEXT;
        }

        K ek = keyFunc.apply(element);
        if ( keyRange.isLeftOf(ek) )
            return Navigate.TERMINATE;

        if ( keyRange.contains(ek) && predicate.test(element) )
            result.set(element);
        return Navigate.NEXT;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void enterLeaf(Range<K> kRange) {
        skipKeyCheeck =  keyRange.contains(kRange);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate illegalMove(Navigate requested, Mutable<V> result) {
        return Navigate.TERMINATE;
    }
}
