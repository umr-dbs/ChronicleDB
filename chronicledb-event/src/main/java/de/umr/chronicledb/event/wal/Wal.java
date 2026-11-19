package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.io.util.SafeCloseable;

import java.io.IOException;
import java.util.Iterator;

/**
 * A write-ahead log (WAL). Every value is durably appended to the log
 * <em>before</em> it is applied to the primary store, so that values that were
 * accepted but not yet persisted by the store can be recovered after a crash.
 *
 * @param <Key>   The key type (unused by the log itself, kept for symmetry with
 *                the store's key/value typing).
 * @param <Value> The logged value type.
 */
public interface Wal<Key, Value> extends SafeCloseable {

    /**
     * Appends the given value to this WAL.
     *
     * @param timeSeriesId The id of the time series the value belongs to.
     * @param value        The value to append.
     * @throws IllegalStateException If this operation is invoked on a closed WAL.
     * @throws IOException           On any error while performing I/O operations.
     */
    void insert(long timeSeriesId, Value value) throws IllegalStateException, IOException;

    /**
     * Appends all elements of the given iterator to this WAL. This default
     * implementation appends the elements one by one via
     * {@link #insert(long, Object)}.
     *
     * @param timeSeriesId The id of the time series the values belong to.
     * @param values       The values to append.
     * @throws IllegalStateException If this operation is invoked on a closed WAL.
     * @throws IOException           On any error while performing I/O operations.
     */
    default void insert(long timeSeriesId, Iterator<Value> values) throws IllegalStateException, IOException {
        while (values.hasNext())
            insert(timeSeriesId, values.next());
    }

    /**
     * Makes everything written so far durable: flushes the current in-memory
     * page to the active segment and forces the segment to disk (fsync).
     *
     * @throws IOException On any I/O error.
     */
    default void checkpoint() throws IOException {
    }

    /**
     * Discards all persisted WAL data and starts over with an empty log. This
     * is only safe to call once the logged data has been made durable elsewhere
     * (e.g., the store has fully persisted it on a clean shutdown).
     *
     * @throws IOException On any I/O error.
     */
    default void discard() throws IOException {
    }
}
