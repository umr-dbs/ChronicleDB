package de.umr.chronicledb.event.store.tabPlus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStoreTest;
import de.umr.chronicledb.event.store.config.SecondaryIndexConfigPojo;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStoreFactory;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.InMemoryDirectOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.InMemoryOutOfOrderQueue;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceLong;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

/**
 * 
 */
public class TABPlusEventStoreTest extends AbstractTABPlusEventStoreTest<TABPlusTree<Long,SystemTimeEvent>> {

	final ContainerFactory cf = (directory, name, blockFactory, blockSize) -> new BlockFileContainer(directory, name, blockSize, false, blockFactory);

	final BufferFactory bf = new BufferFactory() {
		@Override
		public <KE, VA> Buffer<KE, VA> create(int size, BufferBackend<KE, VA> backend) {
			return new MapBuffer<>(size, backend, new LRUEviction<>());
		}
	};

	final ContainerStorageConfig csc = ContainerStorageConfig.create(cf, bf);

	final boolean orderedOOOMerge;

	public TABPlusEventStoreTest(boolean orderedOOOMerge) {
		super(orderedOOOMerge);
		this.orderedOOOMerge = orderedOOOMerge;
	}

	@Override
	protected TABPlusEventStore createTree( TABPlusConfig<SystemTimeKey,SystemTimeEvent> config,
											List<SecondaryIndexConfigPojo> secondaryIndexes,
											int oooSize,
											EventSchema schema,
											EventAggregationConfig aggregationConfig) throws IOException {

		final OutOfOrderStoreFactory oooFactory = new OutOfOrderStoreFactory() {
			@Override
			public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
																						   TABPlusIndexValueDescription<Key, Value> description)  {
				return orderedOOOMerge ?
						new InMemoryOutOfOrderQueue<>(description, oooSize) :
						new InMemoryDirectOutOfOrderQueue<>(description, oooSize);
			}
		};

		Map<Attribute, SecondaryIndex<?>> sIdxs = new HashMap<>();
		for ( var cfg : secondaryIndexes ) {
			sIdxs.put(
					schema.byName(cfg.getAttribute()),
					cfg.toSecondaryIndex(config.getDirectory(),config.getName(),schema,config.getBlockFactory())
			);
		}

		SystemTimeSequenceProvider systemTimeSequenceProvider = new SystemTimeSequenceLong();
		systemTimeSequenceProvider.loadSystemTimeSequence(-1L);

		return new TABPlusEventStore(
				config.getName(),
				new AbstractTABPlusEventStore.TABFactory<>() {
					@Override
					public TABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
						return new TABPlusTree<>(config, csc, callback);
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
