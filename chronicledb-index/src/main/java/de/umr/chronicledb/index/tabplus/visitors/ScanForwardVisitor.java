package de.umr.chronicledb.index.tabplus.visitors;

import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexForwardVisitor;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

/**
 * Visitor implementation for full scan operation.
 * @param <K> The index' key type.
 * @param <V> The index' value type.
 */
public class ScanForwardVisitor<K extends Comparable<K>,V> implements TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<K,V>, K, V, V> {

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
