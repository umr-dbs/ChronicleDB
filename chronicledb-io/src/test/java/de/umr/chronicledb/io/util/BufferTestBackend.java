package de.umr.chronicledb.io.util;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;

/**
 * 
 */
public class BufferTestBackend<T> implements ConcurrentBufferBackend<Long, T> {

	public static class BackendStats<T> {

		private T					value				= null;
		private final AtomicBoolean	updateable			= new AtomicBoolean(false);
		private final AtomicLong	fetchCalls			= new AtomicLong();
		private final AtomicLong	containsCalls		= new AtomicLong();
		private final AtomicLong	isUpdateableCalls	= new AtomicLong();
		private final AtomicLong	updateCalls			= new AtomicLong();
		private final AtomicLong	removeCalls			= new AtomicLong();

		/**
		 * @return the removed
		 */
		public boolean isPresent() {
			return this.value != null;
		}

		/**
		 * @return the removed
		 */
		public boolean isUpdateable() {
			return this.updateable.get();
		}

		/**
		 * @return the fetchCalls
		 */
		public long getFetchCalls() {
			return this.fetchCalls.get();
		}

		/**
		 * @return the containsCalls
		 */
		public long getContainsCalls() {
			return this.containsCalls.get();
		}

		/**
		 * @return the containsCalls
		 */
		public long getIsUpdateableCalls() {
			return this.isUpdateableCalls.get();
		}

		/**
		 * @return the updateCalls
		 */
		public long getUpdateCalls() {
			return this.updateCalls.get();
		}

		/**
		 * @return the removeCalls
		 */
		public long getRemoveCalls() {
			return this.removeCalls.get();
		}

		/**
		 * @return the value
		 */
		public Optional<T> getValue() {
			return Optional.ofNullable(value);
		}

		/**
		 * @param value
		 *            the value to set
		 */
		public void setValue(T value) {
			this.value = value;
		}

		public void remove() {
			this.updateable.set(false);
			this.value = null;
		}
	}

	private final ConcurrentHashMap<Long, BackendStats<T>>	store			= new ConcurrentHashMap<>();

	private final AtomicBoolean								closed			= new AtomicBoolean(false);

	private final AtomicBoolean								failOnNextCall	= new AtomicBoolean(false);

	private final AtomicLong								keySeq			= new AtomicLong();

	public void setFailOnNextCall() {
		failOnNextCall.set(true);
	}

	public void close() {
		closed.compareAndExchange(false, true);
	}

	private void fail() throws IOException {
		if (closed.get())
			throw new IllegalStateException("Backend closed.");
		if (failOnNextCall.compareAndExchange(true, false))
			throw new IOException("Backend failure.");
	}

	public long reserve() {
		long key = keySeq.getAndIncrement();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.updateable.set(true);
		return key;
	}

	public long insert(T value) {
		long key = keySeq.getAndIncrement();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.updateable.set(true);
		bs.setValue(value);
		return key;
	}

	public BackendStats<T> getStats(Long key) {
		return store.computeIfAbsent(key, x -> new BackendStats<>());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(Long key) throws IllegalStateException, IOException {
		fail();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.containsCalls.incrementAndGet();
		return bs.isPresent();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<T> fetch(Long key) throws IllegalStateException, IOException {
		fail();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.fetchCalls.incrementAndGet();
		return bs.getValue();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(Long key) throws IllegalStateException, IOException {
		fail();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.isUpdateableCalls.incrementAndGet();
		return bs.isUpdateable();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(Long key, T value) throws IllegalStateException, IOException {
		fail();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.updateCalls.incrementAndGet();
		if ( !bs.isUpdateable() ) {
			throw new IllegalStateException("Key not present: " + key);
		}
		else {
			bs.setValue(value);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete(Long key) throws IllegalStateException, IOException {
		fail();
		BackendStats<T> bs = store.computeIfAbsent(key, x -> new BackendStats<>());
		bs.removeCalls.incrementAndGet();
		if ( !bs.isPresent() ) {
			throw new IllegalStateException("Key not present: " + key);
		}
		else {
			bs.remove();
		}

	}
}
