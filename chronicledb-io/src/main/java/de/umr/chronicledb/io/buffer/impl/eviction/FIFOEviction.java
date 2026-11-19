package de.umr.chronicledb.io.buffer.impl.eviction;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;

import de.umr.chronicledb.io.buffer.EvictionStrategy;

/**
 * Implements a FIFO (First-in first-out) eviction strategy. That is, that
 * oldest entry in terms of {@link #added(Object) addition} is removed first.
 * 
 * @param <Key>
 *            The key type of the corresponding buffer.
 */
public final class FIFOEviction<Key> implements EvictionStrategy<Key> {

	private final Set<Key>		keySet		= new HashSet<>();
	private final Queue<Key>	entryQueue	= new LinkedList<>();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void added(Key key) {
		if ( keySet.add(key) )
			entryQueue.add(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void accessed(Key key) {
		// Nothing to do
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getKeyCount() {
		return entryQueue.size();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Key> iteratePotentialVictims() {
		return new Iterator<>() {

			final Iterator<Key> src = entryQueue.iterator();

			Key lastKey;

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
				keySet.remove(lastKey);
			}
		};
	}

}
