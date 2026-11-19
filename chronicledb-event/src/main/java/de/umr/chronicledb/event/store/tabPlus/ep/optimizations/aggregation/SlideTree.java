package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.event.Event;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * This tree represents a window represented as a sequence of {@link AggregationSlide slide}. The window
 * is updated by adding new slides and simultaneously removing old ones. The update is done in logarithmic
 * time. Between any two updates, the final aggregation values for the entire window can be retrieved in
 * constant time.
 */
public class SlideTree {

    /**
     * The maximum number of partial aggregates to hold within a tree node
     */
    private static final int maxNodeSize = 6;
    /**
     * The number of slides that make up the entire window.
     */
    private final long steadySlides;
    /**
     * The number of processed slides so far
     */
    private long numSlides = 0;
    /**
     * The root node
     */
    private Node root = new Node();

    /**
     * Creates a new instance.
     *
     * @param steadySlides The number of slides that make up the entire window.
     */
    public SlideTree(long steadySlides) {
        this.steadySlides = steadySlides;
    }

    /**
     * @return The aggregation values for the entire window.
     */
    public AggregationValues<SystemTimeEvent> getAggregationValues() {
        return root.aggregateEntries();
    }

    /**
     * Updates this slide tree by appending the given entries. If this tree
     * is in the steady state already, it also evicts the oldest slide.
     *
     * @param values The aggregation values of the new slide.
     * @return The aggregation values of the updated window.
     */
    public AggregationValues<SystemTimeEvent> update(AggregationValues<SystemTimeEvent> values) {
        // Removal
        if (numSlides >= steadySlides) {
            remove(root);
        }
        // append
        append(root, values);

        // Grow
        if (root.entries.size() > maxNodeSize) {
            Node sibling = root.split();
            Node newRoot = new Node();
            newRoot.entries.add(new NodeEntry(root.aggregateEntries(), root));
            newRoot.entries.add(new NodeEntry(sibling.aggregateEntries(), sibling));
            root = newRoot;
        }
        numSlides++;
        return root.aggregateEntries();
    }

    /**
     * Recursively removes the oldest slide from the given node.
     * Aggregation values are updated accordingly on the path.
     * If the node is empty afterwards it is up to the caller to
     * fix this underflow.
     *
     * @param n The node to remove the oldest slide from.
     */
    private void remove(Node n) {
        // Leaf
        if (n.entries.getFirst().child == null) {
            n.entries.pollFirst();
        } else {
            NodeEntry childEntry = n.entries.getFirst();
            remove(childEntry.child);

            // Empty?
            if (childEntry.child.entries.isEmpty()) {
                n.entries.pollFirst();
            } else {
                childEntry.values = childEntry.child.aggregateEntries();
            }
        }
    }

    /**
     * Recursively appends the given slide to the right flank of the tree.
     * Aggregation values are updated accordingly on the path.
     * If the node overflows afterwards it is up to the caller to
     * fix this.
     *
     * @param n      The node to insert the aggregation values into.
     * @param values The values to append.
     */
    private void append(Node n, AggregationValues<SystemTimeEvent> values) {
        // Leaf
        if (n.entries.isEmpty() || n.entries.getFirst().child == null) {
            n.entries.add(new NodeEntry(values));
        } else {
            NodeEntry childEntry = n.entries.getLast();
            append(childEntry.child, values);

            // Overflow?
            if (childEntry.child.entries.size() >= maxNodeSize) {
                Node newChild = childEntry.child.split();
                n.entries.add(new NodeEntry(newChild.aggregateEntries(), newChild));
            }
            // Update aggregates
            childEntry.values = childEntry.child.aggregateEntries();
        }
    }

    /**
     * Represents an entry within a {@link Node} of the tree. An entry is
     * composed of a child pointer and a partial aggregates summarizing its
     * child node.
     */
    private class NodeEntry {
        /**
         * The child node -- empty (<code>null</code>) if this is an entry of a leaf node
         */
        private final Node child;
        /**
         * The partial aggregate summarizing the child node
         */
        private AggregationValues<SystemTimeEvent> values;

        /**
         * Creates a new instance
         *
         * @param values The aggregates summarizing the child node.
         */
        public NodeEntry(AggregationValues<SystemTimeEvent> values) {
            this(values, null);
        }

        /**
         * Creates a new instance
         *
         * @param values The aggregates summarizing the child node.
         * @param child  The pointer to the child node.
         */
        public NodeEntry(AggregationValues<SystemTimeEvent> values, Node child) {
            this.values = values;
            this.child = child;
        }
    }

    /**
     * Represents a node of the {@link SlideTree}. A node is composed
     * of a list of {@link NodeEntry entries}. If the number of entries
     * exceeds a defined maximum ({@link #maxNodeSize}), the node needs to
     * be split.
     */
    private class Node {
        final Deque<NodeEntry> entries = new ArrayDeque<>();

        AggregationValues<SystemTimeEvent> aggregateEntries() {
            var iter = entries.iterator();
            var result = iter.next().values;
            while (iter.hasNext())
                result = result.merge(iter.next().values);
            return result;
        }

        private Node split() {
            Node result = new Node();
            while (entries.size() > maxNodeSize / 2) {
                result.entries.addFirst(entries.pollLast());
            }
            return result;
        }
    }
}
