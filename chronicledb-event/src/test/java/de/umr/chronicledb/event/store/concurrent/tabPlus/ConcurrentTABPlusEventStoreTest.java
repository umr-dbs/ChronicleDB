package de.umr.chronicledb.event.store.concurrent.tabPlus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStoreFactory;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl.ConcurrentInMemoryDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl.ConcurrentInMemoryOutOfOrderQueue;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStoreTest;
import de.umr.chronicledb.event.store.config.SecondaryIndexConfigPojo;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceLong;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.concurrent.tabplus.ConcurrentTABPlusTree;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentLockingMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentLRUEviction;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainerFactory;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;


/**
 * 
 */
public class ConcurrentTABPlusEventStoreTest extends AbstractTABPlusEventStoreTest<ConcurrentTABPlusTree<Long,SystemTimeEvent>> {

	final ConcurrentContainerFactory cf = (directory, name, blockFactory, blockSize) -> new ConcurrentLockingBlockFileContainer(directory, name, blockSize, false, blockFactory);

	final ConcurrentBufferFactory bf = new ConcurrentBufferFactory() {

		@Override
		public <KE, VA> ConcurrentBuffer<KE, VA> create(int size, ConcurrentBufferBackend<KE, VA> backend) {
			return new ConcurrentLockingMapBuffer<>(size, backend, new ConcurrentLRUEviction<>());
		}
	};

	final ConcurrentContainerStorageConfig csc = ConcurrentContainerStorageConfig.create(cf, bf);

	final boolean orderedOOOMerge;

	public ConcurrentTABPlusEventStoreTest(boolean orderedOOOMerge) {
		super(orderedOOOMerge); this.orderedOOOMerge = orderedOOOMerge;
	}

	@Override
	protected ConcurrentTABPlusEventStore createTree(TABPlusConfig<SystemTimeKey,SystemTimeEvent> config, List<SecondaryIndexConfigPojo> secondaryIndexes, int oooSize, EventSchema schema, EventAggregationConfig aggregationConfig) throws IOException {

		final ConcurrentOutOfOrderStoreFactory oooFactory = new ConcurrentOutOfOrderStoreFactory() {
			@Override
			public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																									 TABPlusIndexValueDescription<Key, Value> description)  {
				return orderedOOOMerge ?
						new ConcurrentInMemoryOutOfOrderQueue<>(description, oooSize) :
						new ConcurrentInMemoryDirectOutOfOrderQueue<>(description, oooSize);
			}
		};

		Map<Attribute, ConcurrentSecondaryIndex<?>> sIdxs = new HashMap<>();
		for ( var cfg : secondaryIndexes ) {
			sIdxs.put(
					schema.byName(cfg.getAttribute()),
					cfg.toConcurrentSecondaryIndex(config.getDirectory(),config.getName(),schema,config.getBlockFactory())
			);
		}

		SystemTimeSequenceProvider systemTimeSequenceProvider = new SystemTimeSequenceLong();
		systemTimeSequenceProvider.loadSystemTimeSequence(-1L);

		return new ConcurrentTABPlusEventStore(
				config.getName(),
				new AbstractTABPlusEventStore.TABFactory<>() {
					@Override
					public ConcurrentTABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
						return new ConcurrentTABPlusTree<>(config, csc, callback);
					}

					@Override
					public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
						return config;
					}

					@Override
					public ContainerStorageConfig getStorageConfig() {
						return csc;
					}
				},
				sIdxs,
				oooFactory.create(config.getDirectory(), config.getName(), config.getValueDescription()),
				schema,
				aggregationConfig,
				systemTimeSequenceProvider
		);
	}
}
