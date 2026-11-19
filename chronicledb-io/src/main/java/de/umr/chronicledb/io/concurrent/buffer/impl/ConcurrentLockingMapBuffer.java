package de.umr.chronicledb.io.concurrent.buffer.impl;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.impl.base.AbstractBufferEntry;
import de.umr.chronicledb.io.buffer.impl.base.AbstractMapBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * A {@link ConcurrentBuffer} implementation backed by a
 * {@link ConcurrentHashMap}, thus allowing concurrent retrievals and
 * modifications to different keys. Read access to entries is protected by a
 * shared lock, while mutating access is protected by an exclusive lock.
 * 
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public final class ConcurrentLockingMapBuffer<Key, Value> extends AbstractMapBuffer<Key, Value> implements ConcurrentBuffer<Key, Value> {

	/** Maintains the keys that are currently in the eviction phase */
	private final Set<Key> removeInProgress = ConcurrentHashMap.newKeySet();

	/**
	 * Creates a new instance based on the given spec.
	 * 
	 * @param maxSize
	 *            The maximum size of this buffer (in elements).
	 * @param backend
	 *            The backend to synchronize with.
	 * @param strategy
	 *            The eviction strategy to apply.
	 */
	public ConcurrentLockingMapBuffer(int maxSize, ConcurrentBufferBackend<Key, Value> backend,
		ConcurrentEvictionStrategy<Key> strategy) {
		super(new ConcurrentHashMap<>(), maxSize, backend, strategy);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected boolean enterEvict(Key key) {
		return removeInProgress.add(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected void exitEvict(Key key) {
		removeInProgress.remove(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentLockingBufferEntry createEntry(Key key, Value value, boolean dirty, boolean isTransient) {
		return new ConcurrentLockingBufferEntry(key, value, dirty, isTransient);
	}

	/**
	 * A concurrent implementation of {@link AbstractBufferEntry}. Read access
	 * to entries is protected by a shared lock, while mutating access is
	 * protected by an exclusive lock.
	 */
	private class ConcurrentLockingBufferEntry extends AbstractBufferEntry<Key, Value> {

		/** The lock to obtain for read- and write operations */
		private final ReadWriteLock lock = new ReentrantReadWriteLock();

		/**
		 * Creates a new instance
		 * 
		 * @param key
		 *            The key of the given value
		 * @param value
		 *            The value to manage
		 * @param dirty
		 *            <code>true</code> if the value is not in sync with the
		 *            backend at the time of construction, <code>false</code>
		 *            otherwise.
		 * @param isTransient
		 * 	 		  Indicator this entry exists in the backend (<code>false</code>) or not (<code>true</code>).
		 */
		ConcurrentLockingBufferEntry(Key key, Value value, boolean dirty, boolean isTransient) {
			super(key, value, dirty, isTransient);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void propagateToBackend(BufferBackend<Key, Value> backend, boolean failFast)
			throws IllegalStateException, IOException {
			// On fail-fast, we try to obtain the read-lock and fail if this is not possible
			if ( failFast && !this.lock.readLock().tryLock() )
				throw new IllegalStateException(
					String.format("Acquiring read-lock for backend propagation failed. Key: %s.", getKey()));
			// Otherwise we wait to acquire the lock.
			else
				this.lock.readLock().lock();

			try {
				super.propagateToBackend(backend, failFast);
			}
			finally {
				this.lock.readLock().unlock();
			}

		}

		/**
		 * Executes the given action on the underlying value with an exclusive
		 * lock. That is, modifications are allowed. The given action should
		 * return <code>true</code> if the value was modified and
		 * <code>false</code> otherwise.
		 * 
		 * @param action
		 *            The action to execute
		 */
		@Override
		protected void applyModification(ModifcationFunction<Value> action) throws IOException {
			lock.writeLock().lock();
			try {
				super.applyModification(action);
			}
			finally {
				lock.writeLock().unlock();
			}
		}

		/**
		 * Executes the given action on the underlying value with a shared lock.
		 * That is, this method should be used for read-only operations.
		 * 
		 * @param action
		 *            The action to execute
		 */
		@Override
		protected <T> T applyRead(Function<Value, T> action) {
			lock.readLock().lock();
			try {
				return super.applyRead(action);
			}
			finally {
				lock.readLock().unlock();
			}
		}

		/**
		 * @return A managed instance of this entry
		 */
		public Managed<Key, Value> getReference() throws EntryDeletedException {
			if ( isDeleted() )
				throw new EntryDeletedException(
					String.format("Cannot obtain ReadOnly for deleted entry. Key: %s.", getKey()));
			return new ManagedImpl();
		}

		/**
		 * @return A read-locked instance of this entry
		 */
		public ReadOnly<Key, Value> getReadOnlyReference() throws EntryDeletedException {
			this.lock.readLock().lock();
			if ( isDeleted() ) {
				this.lock.readLock().unlock();
				throw new EntryDeletedException(
					String.format("Cannot obtain ReadOnly for deleted entry. Key: %s.", getKey()));
			}
			else
				return new ReadOnlyImpl(this.lock.readLock());
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Writable<Key, Value> getWritableReference() throws EntryDeletedException {
			this.lock.writeLock().lock();
			if ( isDeleted() ) {
				this.lock.writeLock().unlock();
				throw new EntryDeletedException(
					String.format("Cannot obtain Writable for deleted entry. Key: %s.", getKey()));
			}
			else
				return new WritableImpl(this.lock.writeLock());
		}

		/* *******************************************************
		 * 
		 * Inner classes
		 * 
		 * *******************************************************/

		/**
		 * Implementation of the {@link Managed} interface.
		 */
		private class ManagedImpl extends AbstractManagedImpl {

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				// Nothing to do
			}
		}

		/**
		 * Implementation of the {@link ReadOnly} interface.
		 */
		private class ReadOnlyImpl extends AbstractReadOnlyImpl {

			private final Lock lock;

			ReadOnlyImpl(Lock lock) {
				super();
				this.lock = lock;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				this.lock.unlock();
			}
		}

		/**
		 * Implementation of the {@link Writable} interface.
		 */
		private class WritableImpl extends AbstractWritableImpl {

			private final Lock lock;

			public WritableImpl(Lock lock) {
				super();
				this.lock = lock;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				this.lock.unlock();
			}

		}
	}
}
