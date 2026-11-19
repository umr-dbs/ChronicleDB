package de.umr.chronicledb.io.concurrent.buffer;

import de.umr.chronicledb.io.buffer.Buffer;

/**
 * This is a marker interface for {@link Buffer buffers} supporting concurrent
 * access (i.e., thread-safe buffers).
 * 
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public interface ConcurrentBuffer<Key, Value> extends Buffer<Key, Value> {

}
