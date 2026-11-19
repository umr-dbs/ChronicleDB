package de.umr.chronicledb.io.util;

import java.util.Iterator;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

public class BufferTestEviction implements ConcurrentEvictionStrategy<Long> {

	public static class EvictionStats {

		private Long				key;
		private final AtomicLong	addedCalls		= new AtomicLong();
		private final AtomicLong	accessedCalls	= new AtomicLong();
		private final AtomicLong	removedCalls	= new AtomicLong();

		public EvictionStats(Long key) {
			this.key = key;
		}

		public boolean isPresent() {
			return key != null;
		}

		public long getAddedCalls() {
			return addedCalls.get();
		}

		public long getAccessedCalls() {
			return accessedCalls.get();
		}

		public long getRemovedCalls() {
			return removedCalls.get();
		}

		public Optional<Long> getKey() {
			return Optional.ofNullable(this.key);
		}

		public void setKey(long key) {
			this.key = key;
		}

		public void remove() {
			this.key = null;
		}
	}

	private final ConcurrentHashMap<Long, EvictionStats>	store		= new ConcurrentHashMap<>();
	private final Queue<Long>						fifoQueue	= new ConcurrentLinkedQueue<>();

	private final AtomicInteger						keyCount	= new AtomicInteger();

	public EvictionStats getStats(Long key) {
		return store.computeIfAbsent(key, x -> new EvictionStats(null));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void added(Long key) {
		EvictionStats es = store.computeIfAbsent(key, x -> new EvictionStats(key));
		if ( !es.isPresent() ) {
			es.setKey(key);
		}
		fifoQueue.add(key);
		keyCount.incrementAndGet();
		es.setKey(key);
		es.addedCalls.incrementAndGet();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void accessed(Long key) {
		EvictionStats es = store.computeIfAbsent(key, x -> new EvictionStats(null));
		es.accessedCalls.incrementAndGet();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getKeyCount() {
		return keyCount.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> iteratePotentialVictims() {
		return new Iterator<>() {

			final Iterator<Long> src = fifoQueue.iterator();
			boolean computedNext = false;
			Long prev = null;

			/**
			 * {@inheritDoc}
			 */
			@Override
			public boolean hasNext() {
				if (!computedNext) {
					prev = computeNext();
				}
				return prev != null;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public Long next() {
				if (!computedNext) {
					prev = computeNext();
				}
				computedNext = false;
				return prev;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public void remove() {
				if (prev != null) {
					var e = store.get(prev);
					e.removedCalls.incrementAndGet();
					e.remove();
					prev = null;
					src.remove();
					keyCount.decrementAndGet();
				}
			}

			private Long computeNext() {
				computedNext = true;
				while (src.hasNext()) {
					var tmp = src.next();
					if (store.get(tmp).isPresent())
						return tmp;
				}
				return null;
			}

		};
	}

}
