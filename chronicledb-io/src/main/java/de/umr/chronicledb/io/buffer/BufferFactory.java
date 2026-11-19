package de.umr.chronicledb.io.buffer;

/**
 * Factory for the buffer to use in this container.
 */
public interface BufferFactory {

	/**
	 * Creates a new buffer of the given size, backed by the given backend.
	 * 
	 * @param size
	 *            The size of the buffer in number of elements.
	 * @param backend
	 *            The backend to use.
	 * @return A new buffer compliant with the given specs.
	 */
	<K, V> Buffer<K, V> create(int size, BufferBackend<K, V> backend);
}