package de.umr.chronicledb.index.tabplus.visitors;

import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexForwardVisitor;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.util.function.Predicate;

/**
 * Visitor implementation for full scan filter operation.
 * @param <K> The index' key type.
 * @param <V> The index' value type.
 */
public class FilterScanForwardVisitor<K extends Comparable<K>,V> implements TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<K,V>, K, V, V> {

    /** The filter predicate */
    private final Predicate<V> predicate;

    /**
     * Creates a new instance.
     * @param predicate The filter predicate.
     */
    public FilterScanForwardVisitor(Predicate<V> predicate) {
        this.predicate = predicate;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<K, V> kvtabPlusIndexEntry, Mutable<V> result) {
        return Navigate.DOWN;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate visitElement(Navigate move, V v, Mutable<V> result) {
        if (predicate.test(v))
            result.set(v);
        return Navigate.NEXT;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Navigate illegalMove(Navigate requested, Mutable<V> result) {
        return Navigate.TERMINATE;
    }
}
