package de.umr.chronicledb.index;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;

/**
 * A visitor/navigator for tree-based indexes. At first the root is presented
 * to the visitor. It then decides how to proceed the tree traversal (see {@link Navigate}).
 * After every move, the resulting element is presented to the visitor. This element is either
 * an inner index entry ({@link #visitIndexEntry(Navigate, Object, Mutable)}) or an actual element stored in
 * the tree ({@link #visitElement(Navigate, Object, Mutable)}).
 * In contrast to an {@link TreeIndexVisitor} this visitor progresses only forward and is allowed to
 * exploit sibling links within a tree. It should be preferred in cases where the tree-path does not
 * need to be tracked during the traversal.
 * At any point, the visitor may yield a result by storing it in the given {@link Mutable}.
 * @param <IndexEntry> The index entry type presented to the visitor.
 * @param <Key> The key type of the index.
 * @param <Element> The element type presented to the visitor.
 * @param <Result> The type of potential results yield by the visitor.
 */
public interface TreeIndexForwardVisitor<IndexEntry,Key extends Comparable<Key>,Element,Result> {

    /**
     * Describes a navigational move withing the tree (relative to the current position).
     */
    enum Navigate {
        DOWN,
        NEXT,
        TERMINATE;
    }

    /**
     * Called when encountering an index entry of the tree.
     * @param move The {@link Navigate move} that lead to the given entry.
     * @param indexEntry The index entry.
     * @param result The mutable to store potential results with.
     * @return The next navigation move.
     */
    Navigate visitIndexEntry(Navigate move, IndexEntry indexEntry, Mutable<Result> result);

    /**
     * Called when encountering an actual element of the tree.
     * @param move The {@link Navigate move} that lead to the given element.
     * @param element The element.
     * @param result The mutable to store potential results with.
     * @return The next navigation move.
     */
    Navigate visitElement(Navigate move, Element element, Mutable<Result> result);

    /**
     * Called whenever an illegal move was requested (i.e., NEXT after visiting the last entry of a page).
     * @param requested The originally requested move.
     * @return The move to make instead.
     */
    Navigate illegalMove(Navigate requested, Mutable<Result> result);

    /**
     * Called every time the visitor changes over to the next leaf.
     * May be used for optimization purposes
     * @param keyRange The key range of the sibling.
     */
    default void enterLeaf(Range<Key> keyRange ) {
    }
}
