package de.umr.chronicledb.index;

import java.io.IOException;
import java.util.function.Predicate;

/**
 * Basic interface for indexes that support update and remove operations. An index assumes that the corresponding Key can
 * be extracted from the values.
 *
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public interface UpdateableIndex<Key, Value> extends Index<Key,Value> {
    /**
     * Removes the first entry with the given key which fulfills the given predicate from the index.
     * @param key The key of the entry to remove
     * @param pred The predicate
     */
    void removeFirst(Key key, Predicate<Value> pred) throws IllegalStateException, IOException;

    /**
     * Extracts the key from newValue and replaces the first value stored for this key
     * which fulfills the given predicate with the new value.
     * @param newValue The new value to store
     * @param pred The predicate
     */
    void updateFirst(Value newValue, Predicate<Value> pred) throws IllegalStateException, IOException;

    /**
     * Removes all entries with the given key from the index,
     * if they fulfill the given predicate.
     * @param key The key of the entries to remove
     * @param pred The predicate
     */
    void removeAll(Key key, Predicate<Value> pred ) throws IllegalStateException, IOException;

    /**
     * Extracts the key from newValue and replaces all values stored for this key with the new value,
     * if they fulfill the given predicate.
     * @param newValue The new value to store
     * @param pred The predicate
     */
    void updateAll(Value newValue, Predicate<Value> pred ) throws IllegalStateException, IOException;

    /**
     * Removes all entries with the given key from the index.
     * @param key The key of the entries to remove
     */
    default void removeAll(Key key) throws IllegalStateException, IOException {
        removeAll( key, x -> true );
    }

    /**
     * Extracts the key from newValue and replaces all values stored for this key with the new value.
     * @param newValue The new value to store
     */
    default void updateAll(Value newValue ) throws IllegalStateException, IOException {
        updateAll( newValue, x -> true );
    }
}
