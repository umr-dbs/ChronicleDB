package de.umr.chronicledb.io.concurrent.buffer;

/**
 * 
 */
public interface ConcurrentBufferFactory {

	/**
	 * Creates a new buffer of the given size, backed by the given backend.
	 * 
	 * @param size
	 *            The size of the buffer in number of elements.
	 * @param backend
	 *            The backend to use.
	 * @return A new buffer compliant with the given specs.
	 */
	<K, V> ConcurrentBuffer<K, V> create(int size, ConcurrentBufferBackend<K, V> backend);
}
