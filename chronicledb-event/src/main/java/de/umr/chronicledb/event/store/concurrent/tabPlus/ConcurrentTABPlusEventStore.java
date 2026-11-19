package de.umr.chronicledb.event.store.concurrent.tabPlus;

import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.index.concurrent.tabplus.ConcurrentTABPlusTree;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

import java.io.IOException;
import java.util.Map;

/**
 * A concurrent implementation of the {@link TABPlusEventStore}.
 */
public final class ConcurrentTABPlusEventStore extends AbstractTABPlusEventStore {
	
	/**
	 * Creates a new ConcurrentEventTABPlusTree instance
	 * @param streamName The name of the stream.
	 * @param tabFactory The primary index factory.
	 * @param secondaryIndexes The secondary indexes.
	 * @param oooStore The out-of-order store.
	 * @param schema The event schema.
	 * @param aggregateConfig The materialized aggregate configuration.
	 * @throws IOException On any error creating the primary index.
	 */
	public ConcurrentTABPlusEventStore(String streamName,
									   TABFactory<ConcurrentTABPlusTree<SystemTimeKey,SystemTimeEvent>> tabFactory,
									   Map<Attribute, ? extends ConcurrentSecondaryIndex<?>> secondaryIndexes,
									   ConcurrentOutOfOrderStore<SystemTimeKey, SystemTimeEvent> oooStore,
									   EventSchema schema,
									   EventAggregationConfig aggregateConfig,
									   SystemTimeSequenceProvider systemtimeSequenceProvider) throws IOException {
		super( streamName, tabFactory, secondaryIndexes, oooStore, schema, aggregateConfig, systemtimeSequenceProvider);
	}
}
