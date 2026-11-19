package de.umr.chronicledb.io.concurrent.buffer;

import de.umr.chronicledb.io.buffer.EvictionStrategy;

/**
 * This is a marker interface for {@link EvictionStrategy eviction strategies}
 * supporting concurrent access (i.e., thread-safe eviction strategies).
 * 
 * @param <Key>
 *            The key type of the associated buffer.
 */
public interface ConcurrentEvictionStrategy<Key> extends EvictionStrategy<Key> {

}
