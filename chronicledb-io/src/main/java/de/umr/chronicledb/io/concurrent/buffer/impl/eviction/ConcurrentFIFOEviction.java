package de.umr.chronicledb.io.concurrent.buffer.impl.eviction;

import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * Implements a FIFO (First-in first-out) eviction strategy. That is, that
 * oldest entry in terms of {@link #added(Object) addition} is removed first.
 * 
 * @param <Key>
 *            The key type of the corresponding buffer.
 */
public final class ConcurrentFIFOEviction<Key> implements ConcurrentEvictionStrategy<Key> {

	private final AtomicInteger						entryCount	= new AtomicInteger();

	private final Set<Key> entrySet	= ConcurrentHashMap.newKeySet();

	private final ConcurrentLinkedQueue<Key>		fifoQueue	= new ConcurrentLinkedQueue<>();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void added(Key key) {
		if ( entrySet.add(key) ) {
			fifoQueue.add(key);
			entryCount.incrementAndGet();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void accessed(Key key) {
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getKeyCount() {
		return entryCount.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Key> iteratePotentialVictims() {
		return new Iterator<>() {

			final Iterator<Key> src = fifoQueue.iterator();

			Key lastKey = null;

			@Override
			public boolean hasNext() {
				return src.hasNext();
			}

			@Override
			public Key next() {
				lastKey = src.next();
				return lastKey;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public void remove() {
				src.remove();
				entrySet.remove(lastKey);
				entryCount.decrementAndGet();
			}

		};
	}

}
