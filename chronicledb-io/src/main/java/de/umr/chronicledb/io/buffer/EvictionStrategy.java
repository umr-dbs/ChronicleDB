package de.umr.chronicledb.io.buffer;

import java.util.Iterator;

/**
 * An EvictionStrategy is used by a {@link Buffer} to determine a victim which
 * is removed in case the buffer's capacity is exceeded.
 * 
 * @param <Key>
 *            The key type of the associated buffer.
 */
public interface EvictionStrategy<Key> {

	/**
	 * Adds the given key to the EvictionStrategy.
	 * 
	 * @param key
	 *            The key to add.
	 */
	void added(Key key);

	/**
	 * Notifies the EvictionStrategy that an access happened to the given key.
	 * 
	 * @param key
	 *            The key that was accessed.
	 */
	void accessed(Key key);

	/**
	 * @return The number of keys currently managed by the EvictionStrategy.
	 */
	int getKeyCount();

	/**
	 * The resulting iterator iterates the keys of this EvictionStrategy in the
	 * order they should be evicted. All implementations must support the
	 * {@link Iterator#remove()} method. This method is called, if a key was
	 * successfully evicted from the {@link Buffer}. The caller needs to ensure,
	 * that remove is called at most once per key.
	 * 
	 * @return The keys in eviction order.
	 */
	Iterator<Key> iteratePotentialVictims();

}
