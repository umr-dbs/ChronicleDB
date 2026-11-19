package de.umr.chronicledb.event.store.tabPlus;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

import java.io.IOException;
import java.util.Map;

/**
 * Implementation of the {@link AbstractTABPlusEventStore} for single-threaded
 * environments. In other words, this implementation is not thread-safe.
 */
public final class TABPlusEventStore extends AbstractTABPlusEventStore {

	/**
	 * Creates a new TABPlusEventStore instance
	 * @param streamName The name of the stream.
	 * @param tabFactory The primary index factory.
	 * @param secondaryIndexes The secondary indexes.
	 * @param oooStore The out-of-order store.
	 * @param schema The event schema.
	 * @param aggregateConfig The materialized aggregate configuration.
	 * @throws IOException On any error creating the primary index.
	 */
	public TABPlusEventStore(String streamName,
							 TABFactory<TABPlusTree<SystemTimeKey, SystemTimeEvent>> tabFactory,
							 Map<Attribute, ? extends SecondaryIndex<?>> secondaryIndexes,
							 OutOfOrderStore<SystemTimeKey, SystemTimeEvent> oooStore,
							 EventSchema schema,
							 EventAggregationConfig aggregateConfig,
							 SystemTimeSequenceProvider systemtimeSequenceProvider) throws IOException {
		super( streamName, tabFactory, secondaryIndexes, oooStore, schema, aggregateConfig, systemtimeSequenceProvider);
	}
}
