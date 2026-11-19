package de.umr.chronicledb.index.tabplus.pages;

import java.util.Objects;

import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

/**
 * Represents an entry of an {@link IndexPage} within the {@link AbstractTABPlusTree}
 * 
 * @param <Key>
 *            The index key type.
 * @param <Value>
 *            The index value type.
 */
public final class IndexEntry<Key extends Comparable<Key>, Value> {

	/**
	 * The separator of this entry. All values found in this sub-tree will have
	 * a key <= this separator
	 */
	private final Key						key;
	/** The id of the root node of the underlying sub-tree */
	private final long						childId;
	/** The materialized aggregates summarizing the underlying sub-tree. */
	private final AggregationValues<Value>	aggregates;

	/**
	 * Creates a new IndexEntry instance
	 * 
	 * @param key
	 *            The separator of this entry. All values found in this sub-tree
	 *            will have a key <= this separator
	 * @param child
	 *            The id of the root node of the underlying sub-tree.
	 * @param aggregates
	 *            The materialized aggregates summarizing the underlying
	 *            sub-tree.
	 */
	public IndexEntry(Key key, long child, AggregationValues<Value> aggregates) {
		assert child >= 0;
		this.key = key;
		this.childId = child;
		this.aggregates = aggregates;
	}

	/**
	 * @return The separator of this entry. All values found in this sub-tree
	 *         will have a key <= this separator.
	 */
	public Key getKey() {
		return this.key;
	}

	/**
	 * @return The id of the root node of the underlying sub-tree
	 */
	public long getChildId() {
		return this.childId;
	}

	/**
	 * @return The materialized aggregates summarizing the underlying sub-tree.
	 */
	public AggregationValues<Value> getAggregates() {
		return this.aggregates;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public int hashCode() {
		return Objects.hash(aggregates, childId, key);
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( getClass() != obj.getClass() )
			return false;
		IndexEntry<?, ?> other = (IndexEntry<?, ?>) obj;
		return Objects.equals(aggregates, other.aggregates) && this.childId == other.childId &&
			Objects.equals(key, other.key);
	}
}