package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;

/**
 * Represents a node of the {@link AbstractTABPlusTree}'s right flank. These
 * nodes are solely kept in main memory. Besides the actual page, a flank entry
 * consists of the predicted id of the managed page as well as the partial
 * materialized aggregates summarizing all entries of the page so far.
 * 
 * @param <Key>
 *            The index key type.
 * @param <Value>
 *            The index value type.
 */
final public class FlankEntry<Key extends Comparable<Key>, Value> {

	private long							predictedId;
	private final TABPlusPage<Key, Value>	page;

	/**
	 * Creates a new FlankEntry instance with an empty set of materialized
	 * aggregates.
	 * 
	 * @param predictedId
	 *            The predicted id for the given page.
	 * @param page
	 *            The page.
	 */
	public FlankEntry(long predictedId, TABPlusPage<Key, Value> page) {
		this.predictedId = predictedId;
		this.page = page;
	}

	/**
	 * @return the predictedId
	 */
	public long getPredictedId() {
		return this.predictedId;
	}

	/**
	 * @return the page
	 */
	public TABPlusPage<Key, Value> getPage() {
		return this.page;
	}

	/**
	 * Updates the predicted id of this entry.
	 * 
	 * @param newId
	 *            The new id prediction.
	 */
	public void updatePredictedId(long newId) {
		this.predictedId = newId;
	}

	/**
	 * Computes the aggregation values of the underlying page.
	 * 
	 * @param desc
	 *            The index description.
	 * @return The aggregation values of the underlying page.
	 */
	public AggregationValues<Value> computeAggregates(TABPlusIndexValueDescription<Key, Value> desc) {
		return this.page.computeAggregates(desc).orElseGet(() -> desc.getAggregationConfig().empty());
	}
}