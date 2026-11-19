package de.umr.chronicledb.index;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.io.util.SafeCloseable;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Basic interface for clustered indexes. An index assumes that the corresponding Key can
 * be extracted from the values.
 *
 * @param <Key>   The key type.
 * @param <Value> The value type.
 */
public interface ClusteredIndex<Key extends Comparable<Key>, Value> extends SafeCloseable {

    /**
     * Inserts the given value into this index.
     *
     * @param value The value to insert
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    void insert(String eventStreamName, Value value) throws IllegalStateException, IOException;

    /**
     * Inserts all elements of the given operator into this index.
     * This is a default implementation that inserts the element one by one via
     * calls to {@link #insert(String, Object)}. Implementations of this interface are strongly
     * encourage to offer more efficient bulk-loading mechanisms.
     *
     * @param values  The values to insert
     * @param ordered Flag if the input data is ordered by key.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default void insert(String eventStreamName, Iterator<Value> values, boolean ordered) throws IllegalStateException, IOException {
        while (values.hasNext())
            insert(eventStreamName, values.next());
    }

    /**
     * Retrieves all elements of this index.
     *
     * @return All elements of this index.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default Cursor<Value> scan(String eventStreamName) throws IllegalStateException, IOException {
        return filter(eventStreamName, x -> true);
    }

    /**
     * Retrieves all elements of this index satisfying the given predicate.
     *
     * @param predicate The predicate to check.
     * @return All elements of this index satisfying the given predicate.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default Cursor<Value> filter(String eventStreamName, Predicate<Value> predicate) throws IllegalStateException, IOException {
        if (!isOpen())
            throw new IllegalStateException("Operation not permitted on closed OrderedIndex.");

        Optional<Range<Key>> keyRange = getKeyRange();
        if (keyRange.isPresent())
            return filter(eventStreamName, keyRange.get(), predicate);
        else {
            return Cursor.emptyCursor();
        }
    }

    /**
     * Retrieves all elements associated with the given key.
     *
     * @param key The key of the elements to retrieve.
     * @return All elements of this index associated with the given key.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default Cursor<Value> get(String eventStreamName, Key key) throws IllegalStateException, IOException {
        return scan(eventStreamName, new Range<>(key, key, true, true));
    }

    /**
     * Retrieves an element associated with the given key. If there are multiple
     * elements, there is no guarantee which of them is returned.
     *
     * @param key The key of the element to retrieve.
     * @return All elements of this index in ascending key order.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default Optional<Value> getFirst(String eventStreamName, Key key) throws IllegalStateException, IOException {
        try (Cursor<Value> kc = get(eventStreamName, key).open()) {
            return kc.hasNext() ? Optional.of(kc.next()) : Optional.empty();
        }
    }

    /**
     * @return The range of keys stored in this index
     */
    Optional<Range<Key>> getKeyRange();


    /**
     * @return The range of keys stored in this index
     */
    //check if this should be on individual timeseries
    Optional<Range<Key>> getKeyRangeForEventStream(String eventStreamName);


    /**
     * Retrieves all elements of this index whose keys fall into the given range
     * in ascending key order.
     *
     * @param range The key range to retrieve.
     * @return All elements of this index whose keys fall into the given range
     * in ascending key order.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    default Cursor<Value> scan(String eventStreamName, Range<Key> range) throws IllegalStateException, IOException {
        return filter(eventStreamName, range, x -> true);
    }


    /**
     * Retrieves all elements of this index that satisfy the given predicate and
     * whose keys fall into the given range in ascending key order.
     *
     * @param keyRange  The key range to retrieve.
     * @param predicate The predicate to check.
     * @return All elements of this index that satisfy the given predicate and
     * whose keys fall into the given range in ascending key order.
     * @throws IllegalStateException If this operation is invoked on a closed index.
     * @throws IOException           On any error while performing I/O operations.
     */
    Cursor<Value> filter(String eventStreamName, final Range<Key> keyRange, Predicate<Value> predicate)
            throws IllegalStateException, IOException;

}
