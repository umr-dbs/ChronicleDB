package de.umr.chronicledb.io.buffer;

import java.io.IOException;
import java.util.Optional;

import de.umr.chronicledb.io.container.Container;

/**
 * A {@link Buffer} is connected to an underlying storage (e.g., a
 * {@link Container}). This connection is abstracted by a so-called
 * {@link BufferBackend}.
 * 
 * @param <Key>
 *            The key type
 * @param <Value>
 *            The type of the managed elements
 *
 */
public interface BufferBackend<Key, Value> {

	/**
	 * Checks if the given key is associated with a value.
	 * 
	 * @param key
	 *            The key to check.
	 * @return <code>true</code> if the given key is associated with a value,
	 *         <code>false</code> otherwise.
	 * @throws IllegalStateException
	 *             If the backend is in a state which does not allow to perform
	 *             the requested operation (e.g., closed).
	 * @throws IOException
	 *             On any error while performing the operation.
	 */
	boolean contains(Key key) throws IllegalStateException, IOException;

	/**
	 * Checks if the given key may be updated.
	 * 
	 * @param key
	 *            The key to check.
	 * @return <code>true</code> if the given key may be updated,
	 *         <code>false</code> otherwise.
	 * @throws IllegalStateException
	 *             If the backend is in a state which does not allow to perform
	 *             the requested operation (e.g., closed).
	 * @throws IOException
	 *             On any error while performing the operation.
	 */
	boolean isUpdateable(Key key) throws IllegalStateException, IOException;

	/**
	 * Fetches the value associated with the given key from the underlying
	 * storage.
	 * 
	 * @param key
	 *            The key of the value to fetch.
	 * @return The value associated with the given key.
	 * @throws IllegalStateException
	 *             If the backend is in a state which does not allow to perform
	 *             the requested operation (e.g., closed).
	 * @throws IOException
	 *             On any error while performing the operation.
	 */
	Optional<Value> fetch(Key key) throws IllegalStateException, IOException;

	/**
	 * Updates the value associated with the given key to the given value in the
	 * underlying storage.
	 * 
	 * @param key
	 *            The key to update.
	 * @param value
	 *            The new value for the given key.
	 * @throws IllegalStateException
	 *             If the backend is in a state which does not allow to perform
	 *             the requested operation (e.g., closed).
	 * @throws IOException
	 *             On any error while performing the operation.
	 */
	void update(Key key, Value value) throws IllegalStateException, IOException;

	/**
	 * Removes the value associated with the given key from the underlying
	 * storage.
	 * 
	 * @param key
	 *            The key to remove.
	 * @throws IllegalStateException
	 *             If the backend is in a state which does not allow to perform
	 *             the requested operation (e.g., closed).
	 * @throws IOException
	 *             On any error while performing the operation.
	 */
	void delete(Key key) throws IllegalStateException, IOException;

}
