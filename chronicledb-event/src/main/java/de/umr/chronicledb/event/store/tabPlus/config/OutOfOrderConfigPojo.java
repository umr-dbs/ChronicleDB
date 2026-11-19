package de.umr.chronicledb.event.store.tabPlus.config;

import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStoreFactory;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl.*;
import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStoreFactory;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.*;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Configures the handling of out-of-order events for an {@link AbstractTABPlusEventStore}
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OutOfOrderConfigPojo {
	
	/**
	 * @return An {@link OutOfOrderStoreFactory} matching this configuration.
	 */
	public OutOfOrderStoreFactory toOutOfOrderStoreFactory() {
		
		switch ( type ) {
			case IN_MEMORY:
				return new OutOfOrderStoreFactory() {
					
					@Override
					public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
						TABPlusIndexValueDescription<Key, Value> description) {
						return new InMemoryOutOfOrderQueue<>(description, mergeCount);
					}
				};
			case MEMORY_MAPPED_DIRECT:
				return new OutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
						TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new MemoryMappedDirectOutOfOrderQueue<>(description, oooFile, capacity);
					}
				};
			case MEMORY_MAPPED_INDEXED:
				return new OutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
						TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new MemoryMappedIndexedOutOfOrderQueue<>(description, oooFile, capacity);
					}
				};
			case BLOCK_DIRECT:
				return new OutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
						TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new BlockDirectOutOfOrderQueue<>(description, oooFile, blockSize, directIO, blockFactoryConfig.toBlockFactory(), capacity);
					}
				};
			case BLOCK_INDEXED:
				return new OutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
						TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new BlockIndexedOutOfOrderQueue<>(description, oooFile, blockSize, directIO, blockFactoryConfig.toBlockFactory(), capacity);
					}
				};
				
			default:
				throw new IllegalArgumentException("Illegal type: " + type);
		}
	}


	/**
	 * @return An {@link ConcurrentOutOfOrderStoreFactory} matching this configuration.
	 */
	public ConcurrentOutOfOrderStoreFactory toConcurrentOutOfOrderStoreFactory() {

		switch ( type ) {
			case IN_MEMORY:
				return new ConcurrentOutOfOrderStoreFactory() {

					@Override
					public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																											 TABPlusIndexValueDescription<Key, Value> description) {
						return new ConcurrentInMemoryOutOfOrderQueue<>(description, mergeCount);
					}
				};
			case MEMORY_MAPPED_DIRECT:
				return new ConcurrentOutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																								   TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new ConcurrentMemoryMappedDirectOutOfOrderQueue<>(description, oooFile, capacity);
					}
				};
			case MEMORY_MAPPED_INDEXED:
				return new ConcurrentOutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																								   TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new ConcurrentMemoryMappedIndexedOutOfOrderQueue<>(description, oooFile, capacity);
					}
				};
			case BLOCK_DIRECT:
				return new ConcurrentOutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																								   TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new ConcurrentBlockDirectOutOfOrderQueue<>(description, oooFile, blockSize, directIO, blockFactoryConfig.toBlockFactory(), capacity);
					}
				};
			case BLOCK_INDEXED:
				return new ConcurrentOutOfOrderStoreFactory() {
					@Override
					public <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name,
																								   TABPlusIndexValueDescription<Key, Value> description) throws IOException {
						final Path oooFile = directory.resolve(name + ".ooo");
						return new ConcurrentBlockIndexedOutOfOrderQueue<>(description, oooFile, blockSize, directIO, blockFactoryConfig.toBlockFactory(), capacity);
					}
				};
			default:
				throw new IllegalArgumentException("Illegal type: " + type);
		}
	}

	
	/** Descrption of the out-of-order store type */
	public enum Type { IN_MEMORY, MEMORY_MAPPED_DIRECT, MEMORY_MAPPED_INDEXED, BLOCK_DIRECT, BLOCK_INDEXED }

	/** The type */
	@NonNull
	private Type type = Type.IN_MEMORY;
	
	/** The maximum number of events to store. If this number is reached, a merge is triggered (in-memory variant only) */
	private int mergeCount = 200;
	
	/** The maximum capacity (in bytes) of disk based variants */
	private int capacity = 100 * 1024 * 1024;
	
	/** The block size, only used in block based variants */
	private int blockSize = 8192;
	
	/** Direct I/O flag, only used in block based variants */
	private boolean directIO = false;

	/** Block factory config, only used in block based variants */
	private BlockFactoryConfigPojo blockFactoryConfig = new BlockFactoryConfigPojo();
	
	
	public static OutOfOrderConfigPojo inMemory(int mergeCount) {
		OutOfOrderConfigPojo result = new OutOfOrderConfigPojo();
		result.type = Type.IN_MEMORY;
		result.mergeCount = mergeCount;
		return result;
	}
}