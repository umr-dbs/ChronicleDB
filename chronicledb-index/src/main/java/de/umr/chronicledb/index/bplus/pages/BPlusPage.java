package de.umr.chronicledb.index.bplus.pages;

import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;

import java.util.OptionalLong;

/**
 * Basic representation of a B+-Tree node.
 */
public abstract class BPlusPage<Key extends Comparable<Key>, Value> {

    /** Internal mapping for unset page reference */
    private static final long	UNMAPPED_POINTER	= Long.MIN_VALUE;

    /**
     * The id of the right neighbor on the same level
     */
    long nextId = UNMAPPED_POINTER;

    public OptionalLong getNextId() {
        return nextId == UNMAPPED_POINTER ? OptionalLong.empty() : OptionalLong.of(nextId);
    }

    public void setNextId(OptionalLong nextId) {
        this.nextId = nextId.orElse(UNMAPPED_POINTER);
    }

    public abstract int getEntryCount();

    public BPlusLeafPage<Key,Value> asLeaf() {
        return (BPlusLeafPage<Key,Value>) this;
    }

    public BPlusIndexPage<Key,Value> asIndex() {
        return (BPlusIndexPage<Key,Value>) this;
    }

    /**
     * @return <code>true</code> if this node is a leaf node, <code>false</code>
     * otherwise.
     */
    public abstract boolean isLeaf();

    /**
     * @param pl The page limits
     * @return <code>true</code> if this node has less than the specified minimum of
     * entries, <code>false</code> otherwise.
     */
    public abstract boolean underflows(BPlusPageLimits<Key,Value> pl);

    /**
     * @param pl The page limits
     * @return <code>true</code> if this node has more than the specified maximum of
     * entries, <code>false</code> otherwise.
     */
    public abstract boolean overflows(BPlusPageLimits<Key,Value> pl);

    /**
     * @param pl The page limits
     * @return <code>true</code> if this node is able to borrow 1 element without
     * underflowing, <code>false</code> otherwise.
     */
    public abstract boolean canBorrowElements(BPlusPageLimits<Key,Value> pl);

    /**
     * @return The maximum key of this page
     */
    public abstract Key getMaxKey(BPlusIndexValueDescription<Key,Value> vd);

    /**
     * @return <code>true</code> if this node does not contain any entries,
     * <code>false</code> otherwise.
     */
    public abstract boolean isEmpty();

    public abstract BPlusPage<Key, Value> split();

    public abstract void borrowFromRightNeighbor(BPlusPage<Key, Value> neighbor);

    public abstract void mergeRightNeighbor(BPlusPage<Key, Value> neighbor);
}
