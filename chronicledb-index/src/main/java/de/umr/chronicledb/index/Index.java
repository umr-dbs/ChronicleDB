package de.umr.chronicledb.index;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Predicate;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.io.util.SafeCloseable;

/**
 * Basic interface for indexes. An index assumes that the corresponding Key can
 * be extracted from the values.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public interface Index<Key, Value> extends SafeCloseable {

	/**
	 * Inserts the given value into this index.
	 * 
	 * @param value
	 *            The value to insert
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	void insert(Value value) throws IllegalStateException, IOException;

	/**
	 * Inserts all elements of the given operator into this index.
	 * This is a default implementation that inserts the element one by one via
	 * calls to {@link #insert(Object)}. Implementations of this interface are strongly
	 * encourage to offer more efficient bulk-loading mechanisms.
	 * @param values The values to insert
	 * @param ordered Flag if the input data is ordered by key.
	 * @throws IllegalStateException
	 * 				If this operation is invoked on a closed index.
	 * @throws IOException
	 * 				On any error while performing I/O operations.
	 */
	default void insert(Iterator<Value> values, boolean ordered) throws IllegalStateException, IOException {
		while ( values.hasNext() )
			insert(values.next());
	}

	/**
	 * Retrieves all elements of this index.
	 * 
	 * @return All elements of this index.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	default Cursor<Value> scan() throws IllegalStateException, IOException {
		return filter(x -> true);
	}

	/**
	 * Retrieves all elements of this index satisfying the given predicate.
	 * 
	 * @param predicate
	 *            The predicate to check.
	 * @return All elements of this index satisfying the given predicate.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException;

	/**
	 * Retrieves all elements associated with the given key.
	 * 
	 * @param key
	 *            The key of the elements to retrieve.
	 * @return All elements of this index associated with the given key.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	Cursor<Value> get(Key key) throws IllegalStateException, IOException;

	/**
	 * Retrieves an element associated with the given key. If there are multiple
	 * elements, there is no guarantee which of them is returned.
	 * 
	 * @param key
	 *            The key of the element to retrieve.
	 * @return All elements of this index in ascending key order.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	default Optional<Value> getFirst(Key key) throws IllegalStateException, IOException {
		try (Cursor<Value> kc = get(key).open()) {
			return kc.hasNext() ? Optional.of(kc.next()) : Optional.empty();
		}
	}

}
