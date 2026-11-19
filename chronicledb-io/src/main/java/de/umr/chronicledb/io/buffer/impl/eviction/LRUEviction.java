package de.umr.chronicledb.io.buffer.impl.eviction;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import de.umr.chronicledb.io.buffer.EvictionStrategy;

/**
 * Implements a LRU (least recently used) eviction strategy. That is, the
 * element that was least recently accessed is removed first.
 * 
 * @param <Key>
 *            The key type of the corresponding buffer.
 */
public final class LRUEviction<Key> implements EvictionStrategy<Key> {

	private final Map<Key, Boolean> keySet = new LinkedHashMap<>(100, .75f, true);

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void added(Key key) {
		keySet.putIfAbsent(key, Boolean.TRUE);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void accessed(Key key) {
		keySet.get(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getKeyCount() {
		return keySet.size();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Key> iteratePotentialVictims() {
		return keySet.keySet().iterator();
	}

}
