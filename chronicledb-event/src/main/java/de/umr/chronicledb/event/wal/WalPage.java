package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.index.IndexValueDescription;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/**
 * A fixed-size, in-memory buffer that accumulates framed {@link WalRecord}s
 * before they are flushed to the active segment file. This is the WAL's "flush
 * unit": records are appended until the page is full, at which point the used
 * bytes are written to disk and the page is reset for reuse.
 *
 * @param <Key>   The index key type.
 * @param <Value> The logged value type.
 */
class WalPage<Key, Value> {

    /** The backing buffer. Bytes {@code [0, position())} hold framed records. */
    private final ByteBuffer bytes;

    private WalPage(ByteBuffer bytes) {
        this.bytes = bytes;
    }

    /**
     * Creates a new, empty page of the given capacity.
     *
     * @param pageSize The page capacity in bytes.
     */
    static <Key, Value> WalPage<Key, Value> create(int pageSize) {
        ByteBuffer buffer = ByteBuffer.allocate(pageSize);
        return new WalPage<>(buffer);
    }

    /**
     * Appends a framed record for the given value to this page if there is
     * sufficient space.
     *
     * @param timeSeriesId The time-series id.
     * @param value        The value to append.
     * @param desc         The value description (provides the serializer).
     * @return The number of bytes written, or empty if the page is full.
     */
    OptionalInt append(long timeSeriesId, Value value, IndexValueDescription<Key, Value> desc) {
        return WalRecord.write(bytes, timeSeriesId, value, desc.getValueSerializer());
    }

    /**
     * @return A buffer positioned at 0 with limit set to the number of used
     *         bytes, suitable for writing this page's contents to a channel.
     */
    ByteBuffer flip() {
        ByteBuffer view = bytes.duplicate();
        view.flip();
        return view;
    }

    /** @return The number of bytes currently used in this page. */
    int dataLength() {
        return bytes.position();
    }

    /** @return {@code true} if this page holds no records. */
    boolean isEmpty() {
        return bytes.position() == 0;
    }

    /** @return The total capacity of this page in bytes. */
    int capacity() {
        return bytes.capacity();
    }

    /** Clears this page for reuse (discards its current contents). */
    void reset() {
        bytes.clear();
    }
}
