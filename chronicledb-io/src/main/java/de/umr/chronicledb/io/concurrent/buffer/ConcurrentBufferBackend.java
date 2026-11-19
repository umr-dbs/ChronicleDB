package de.umr.chronicledb.io.concurrent.buffer;

import de.umr.chronicledb.io.buffer.BufferBackend;

/**
 * This is a marker interface for {@link BufferBackend buffer backends}
 * supporting concurrent access (i.e., thread-safe buffer backends).
 * 
 * @param <Key>
 *            The key type of the underlying buffer.
 * @param <Value>
 *            The value type of the underlying buffer.
 */
public interface ConcurrentBufferBackend<Key, Value> extends BufferBackend<Key, Value> {

}
