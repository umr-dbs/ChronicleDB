package de.umr.chronicledb.index.tabplus.base;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;

/**
 * Basic scope for queries and out-of-order merging. Essentially provides
 * easy access to the righ flank represented by the underlying {@link TABPlusStateSnapshot}.
 */
abstract class BaseTreeScope<Key extends Comparable<Key>, Value> {

	/** The snapshot this scope is based on */
	private final TABPlusStateSnapshot<Key, Value>		snapshot;
	/** The materialized right flank pages */
	protected final Map<Long, TABPlusPage<Key, Value>>	transientFlank;
	/** The id of the root page */
	private  long										rootId;

	/**
	 * Creates a new BaseTreeScope instance
	 */
	BaseTreeScope(TABPlusConfig<Key, Value> config, TABPlusStateSnapshot<Key, Value> snapshot) {
		this.snapshot = snapshot;
		this.transientFlank = new HashMap<>();

		final List<FlankEntry<Key, Value>> rightFlank = snapshot.getFlank();

		FlankEntry<Key, Value> fe = rightFlank.get(0);
		long tmpRootId = fe.getPredictedId();
		AggregationValues<Value> aggregates = fe.computeAggregates(config.getValueDescription());
		transientFlank.put(tmpRootId, fe.getPage());

		// Anchor transient children in parent node
		for (int i = 1; i < rightFlank.size(); i++) {
			fe = rightFlank.get(i);

			IndexPage<Key, Value> ip = fe.getPage().asIndex();

			IndexEntry<Key, Value> ie = new IndexEntry<>(snapshot.getKeyRange().getUpper(), tmpRootId,
				aggregates);
			ip.append(ie, config.getValueDescription());

			if ( transientFlank.put(fe.getPredictedId(), ip) != null ) {
				throw new IllegalStateException(
					String.format("Flank contains predicted id %d twice.", fe.getPredictedId()));
			}

			tmpRootId = fe.getPredictedId();
			aggregates = fe.computeAggregates(config.getValueDescription());
		}
		this.rootId = tmpRootId;
	}
	
	/**
	 * @return the rootId
	 */
	protected final long getRootId() {
		return this.rootId;
	}
	
	/**
	 * @param rootId the rootId to set
	 */
	protected final void setRootId(long rootId) {
		this.rootId = rootId;
	}

	/**
	 * @return The snapshot this scope is based on.
	 */
	public TABPlusStateSnapshot<Key, Value> getSnapshot() {
		return snapshot;
	}

}
