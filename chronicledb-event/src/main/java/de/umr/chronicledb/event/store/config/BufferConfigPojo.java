package de.umr.chronicledb.event.store.config;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.EvictionStrategy;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.FIFOEviction;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentLockingMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentFIFOEviction;
import de.umr.chronicledb.io.concurrent.buffer.impl.eviction.ConcurrentLRUEviction;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/**
 * Configures the {@link Buffer} to use.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BufferConfigPojo {

	/**
	 * @return A {@link BufferFactory} for this configuration
	 */
	public BufferFactory toBufferFactory() {
		if (type == BufferType.MAP) {
			return new BufferFactory() {
				@Override
				public <K, V> Buffer<K, V> create(int size, BufferBackend<K, V> backend) {
					return new MapBuffer<>(size, backend, evictionStrategyFromConfigPojo());
				}
			};
		}
		throw new IllegalArgumentException("Unknown BufferType: " + type);
	}

	/**
	 * Generates a buffer eviction instance for the given configuration.
	 * @return A buffer eviction instance factory for the given configuration.
	 */
	private <K> EvictionStrategy<K> evictionStrategyFromConfigPojo() {
		switch (evictionType) {
			case FIFO:
				return new FIFOEviction<>();
			case LRU:
				return new LRUEviction<>();
			default:
				throw new IllegalArgumentException(
						"Unknown EvictionType: " + evictionType);
		}
	}

	public ConcurrentBufferFactory toConcurrentBufferFactory() {
		if (type == BufferConfigPojo.BufferType.MAP) {
			return new ConcurrentBufferFactory() {
				@Override
				public <K, V> ConcurrentBuffer<K, V> create(int size, ConcurrentBufferBackend<K, V> backend) {
					return new ConcurrentLockingMapBuffer<>(size, backend,
							concurrentEvictionStrategyFromConfigPojo());
				}
			};
		}
		throw new IllegalArgumentException("Unknown BufferType: " + type);
	}

	/**
	 * Generates a concurrent buffer eviction instance.
	 * @return A buffer eviction instance factory for the given configuration.
	 */
	private <K> ConcurrentEvictionStrategy<K> concurrentEvictionStrategyFromConfigPojo() {
		switch (evictionType) {
			case FIFO:
				return new ConcurrentFIFOEviction<>();
			case LRU:
				return new ConcurrentLRUEviction<>();
			default:
				throw new IllegalArgumentException(
						"Unknown EvictionType: " + evictionType);
		}
	}

	
	/** Describes the buffer type */
	public enum BufferType { MAP }
	
	/** Describes the eviction strategy to use */
	public enum EvictionType { FIFO , LRU }
	
	
	/** The buffer type */
	@NonNull
	private BufferType type = BufferType.MAP;
	
	/** The eviction strategy */
	@NonNull
	private EvictionType evictionType = EvictionType.LRU;
	
	/** The buffer capacity as number of elements */
	private int capacity = 1000;
}
