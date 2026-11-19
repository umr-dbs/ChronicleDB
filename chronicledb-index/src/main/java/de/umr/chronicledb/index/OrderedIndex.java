package de.umr.chronicledb.index;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Predicate;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;

/**
 * Extended {@link Index} interface for Key-Types that implement the
 * {@link Comparable} interface. This allows implementing additional methods
 * like range-scans ({@link #scan(Range)}.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public interface OrderedIndex<Key extends Comparable<Key>, Value> extends Index<Key, Value> {

	/**
	 * @return The range of keys stored in this index
	 */
	Optional<Range<Key>> getKeyRange();

	/**
	 * Retrieves all elements of this index whose keys fall into the given range
	 * in ascending key order.
	 * 
	 * @param range
	 *            The key range to retrieve.
	 * @return All elements of this index whose keys fall into the given range
	 *         in ascending key order.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	default Cursor<Value> scan(Range<Key> range) throws IllegalStateException, IOException {
		return filter(range, x -> true);
	}


	/**
	 * Retrieves all elements of this index that satisfy the given predicate in
	 * ascending key order.
	 * 
	 * @param predicate
	 *            The predicate to check.
	 * @return All elements of this index that satisfy the given predicate in
	 *         ascending key order.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	@Override
	default Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException {
		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed OrderedIndex.");

		Optional<Range<Key>> keyRange = getKeyRange();
		if ( keyRange.isPresent() )
			return filter(keyRange.get(), predicate);
		else {
			return Cursor.emptyCursor();
		}
	}

	/**
	 * Retrieves all elements of this index that satisfy the given predicate and
	 * whose keys fall into the given range in ascending key order.
	 * 
	 * @param keyRange
	 *            The key range to retrieve.
	 * @param predicate
	 *            The predicate to check.
	 * @return All elements of this index that satisfy the given predicate and
	 *         whose keys fall into the given range in ascending key order.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	Cursor<Value> filter(final Range<Key> keyRange, Predicate<Value> predicate)
		throws IllegalStateException, IOException;

	/**
	 * Retrieves all elements associated with the given key in ascending key
	 * order.
	 * 
	 * @param key
	 *            The key of the elements to retrieve.
	 * @return All elements of this index associated with the given key in
	 *         ascending key order.
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	@Override
	default Cursor<Value> get(Key key) throws IllegalStateException, IOException {
		return scan(new Range<>(key, key, true, true));
	}
}
