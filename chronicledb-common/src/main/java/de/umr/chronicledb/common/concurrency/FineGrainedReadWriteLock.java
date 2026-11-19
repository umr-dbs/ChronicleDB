package de.umr.chronicledb.common.concurrency;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * A small overhead dynamic read/write locking facility. This is helpful to lock
 * instances based on a unique key for a dynamic key-set.
 */
public class FineGrainedReadWriteLock<Key> {

	/**
	 * A locked instance holds a lock until its close method is invoked. To
	 * avoid deadlocks, every obtained instance MUST be released via
	 * {@link #close()}.
	 */
	public interface Locked extends AutoCloseable {

		/**
		 * Releases the underlying lock. It is safe to invoke this method
		 * multiple times.
		 */
		@Override
		void close();
	}

	/** The backing store for locks currently in use */
	private final ConcurrentHashMap<Key, LockRef> lockMap =
		new ConcurrentHashMap<>(2 * Runtime.getRuntime().availableProcessors());

	/**
	 * Obtains a write-lock for the given key and returns it. The returned
	 * {@link Locked} MUST be released via {@link Locked#close()} in order to
	 * avoid deadlocks.
	 * 
	 * @param key
	 *            The key to obtain the write lock for.
	 * @return A write-lock for the given key.
	 */
	public Locked getWriteLock(Key key) {
		LockRef lr = getLockRef(key);
		try {
			return new WriteLocked(key, lr);
		}
		finally {
			// release temporary ref.
			lr.refCount.decrementAndGet();
		}
	}

	/**
	 * Obtains a write-lock for the given key and returns it. The returned
	 * {@link Locked} MUST be released via {@link Locked#close()} in order to
	 * avoid deadlocks.
	 * 
	 * @param key
	 *            The key to obtain the write lock for.
	 * @return A write-lock for the given key.
	 */
	public Locked getReadLock(Key key) {
		LockRef lr = getLockRef(key);
		try {
			return new ReadLocked(key, lr);
		}
		finally {
			// release temporary ref.
			lr.refCount.decrementAndGet();
		}

	}

	/**
	 * Helper for computations common LockRef retrieval.
	 * 
	 * @param key
	 *            The key to obtain the LockRef for.
	 * @return The LockRef for the given key.
	 */
	private LockRef getLockRef(Key key) {
		return lockMap.compute(key, (k, lr) -> {
			if ( lr == null )
				lr = new LockRef();
			// Temporary increase ref count.
			lr.refCount.incrementAndGet();
			return lr;
		});
	}

	/* **************************************************************
	 * 
	 * INNER CLASSES
	 * 
	 * **************************************************************/

	/**
	 * Helper holding a reference count and the actual lock.
	 */
	private static class LockRef {

		private final ReentrantReadWriteLock	lock		= new ReentrantReadWriteLock();
		private final AtomicLong				refCount	= new AtomicLong(0);
	}

	private abstract class AbstractLocked implements Locked {

		/** The key this instance refers to */
		private final Key			key;

		private final AtomicBoolean	closed	= new AtomicBoolean(false);

		AbstractLocked(Key key, LockRef lr) {
			this.key = key;
			getLock(lr.lock).lock();
			lr.refCount.incrementAndGet();
		}

		@Override
		public final void close() {
			// Ensure at most once
			if (!closed.compareAndExchange(false, true)) {
				// Release lock and remove from map if possible
				lockMap.computeIfPresent(key, (k, lr) -> {
					getLock(lr.lock).unlock();
					if ( lr.refCount.decrementAndGet() == 0 )
						return null;
					else
						return lr;
				});
			}
		}

		abstract Lock getLock(ReentrantReadWriteLock lock);

	}

	/**
	 * A {@link Locked} instance for a read lock (i.e. a shared lock).
	 */
	private class ReadLocked extends AbstractLocked {

		private ReadLocked(Key key, LockRef lr) {
			super(key, lr);
		}

		@Override
		Lock getLock(ReentrantReadWriteLock lock) {
			return lock.readLock();
		}
	}

	/**
	 * A {@link Locked} instance for a write lock (i.e. an exclusive lock).
	 */
	private class WriteLocked extends AbstractLocked {

		private WriteLocked(Key key, LockRef lr) {
			super(key, lr);
		}

		@Override
		Lock getLock(ReentrantReadWriteLock lock) {
			return lock.writeLock();
		}
	}

}
