package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.io.util.SafeCloseable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.OptionalInt;

/**
 * The write path of the {@link WriteAheadLog}. Records are framed into an
 * in-memory {@link WalPage} and flushed to the active {@link WalSegment} once
 * the page fills up (or on an explicit {@link #checkpoint()}). Segments are
 * rolled over once they reach the configured size.
 *
 * <p>All mutating operations are synchronized so the writer can be shared by
 * concurrent inserters.
 *
 * @param <Key>   The index key type.
 * @param <Value> The logged value type.
 */
class WalWriter<Key, Value> implements SafeCloseable {

    private static final Logger log = LogManager.getLogger();

    private final WalConfig<Key, Value> config;
    private final WalSegmentRegistry registry;
    private final WalPage<Key, Value> page;
    private final Object lock = new Object();

    private WalSegment segment;
    private volatile boolean closed = false;

    WalWriter(WalConfig<Key, Value> config) throws IOException {
        this.config = config;
        this.registry = new WalSegmentRegistry(config.getDirectory(), config.getName());
        this.page = WalPage.create(config.getPageSize());
        this.segment = registry.openOrCreateActive();
    }

    /**
     * Appends the given value to the log. The record is guaranteed to be in the
     * active segment's channel (OS buffers) once a page flush occurs; it is
     * forced to disk on {@link #checkpoint()}, segment rollover, and {@link #close()}.
     *
     * @param timeSeriesId The time-series id.
     * @param value        The value to append.
     */
    void append(long timeSeriesId, Value value) throws IOException {
        ensureOpen();
        final IndexValueDescription<Key, Value> desc = config.descriptionFor(timeSeriesId);
        synchronized (lock) {
            OptionalInt written = page.append(timeSeriesId, value, desc);
            if (!written.isPresent()) {
                flushPage();
                written = page.append(timeSeriesId, value, desc);
                if (!written.isPresent()) {
//                    throw new IOException("");
                    // The record does not even fit into an empty page.
                    writeOversizedRecord(timeSeriesId, value, desc.getValueSerializer());
                }
            }
        }
    }


    /**
     * Writes an already-serialized batch of framed records to the active segment
     * in a single {@code write}. Any records still buffered in the page from prior
     * {@link #append} calls are flushed first, so append order is preserved.
     *
     * <p>This does not fsync — call {@link #checkpoint()} afterwards for a
     * durability point (the group-commit barrier).
     *
     * @param data A buffer positioned at 0 with its limit at the end of the batch bytes.
     */
    void appendBatch(ByteBuffer data) throws IOException {
        ensureOpen();
        synchronized (lock) {
            flushPage();
            segment.append(data);
            rolloverIfNeeded();
        }
    }

    /** Flushes the in-memory page to the active segment and forces it to disk. */
    void checkpoint() throws IOException {
        ensureOpen();
        synchronized (lock) {
            flushPage();
            segment.force();
        }
    }

    /**
     * Discards all persisted segments and starts over with a fresh, empty
     * segment. Only safe once the logged data is durable elsewhere.
     */
    void discardAll() throws IOException {
        synchronized (lock) {
            page.reset();
            segment.close();
            registry.deleteAllSegments();
            segment = registry.openOrCreateActive();   // recreates segment 0
        }
    }

    /* ------------------------------------------------------------------ */

    private void flushPage() throws IOException {
        if (page.isEmpty())
            return;
        ByteBuffer data = page.flip();
        segment.append(data);
        page.reset();
        if (config.isFsyncOnFlush())
            segment.force();
        rolloverIfNeeded();
    }

    private void writeOversizedRecord(long timeSeriesId, Value value, Serializer<Value> serializer) throws IOException {
        int capacity = Math.max(config.getPageSize() * 2, WalRecord.MIN_RECORD_BYTES);
        while (true) {
            ByteBuffer big = ByteBuffer.allocate(capacity);
            OptionalInt written = WalRecord.write(big, timeSeriesId, value, serializer);
            if (written.isPresent()) {
                big.flip();
                log.debug("Writing oversized WAL record of {} bytes (> page size {}).",
                        written.getAsInt(), config.getPageSize());
                segment.append(big);
                if (config.isFsyncOnFlush())
                    segment.force();
                rolloverIfNeeded();
                return;
            }
            if (capacity > (1 << 30))
                throw new IOException("WAL record exceeds 1 GiB; refusing to write.");
            capacity <<= 1;
        }
    }

    private void rolloverIfNeeded() throws IOException {
        if (segment.size() >= config.getSegmentSizeBytes()) {
            segment.force();
            segment.close();
            long nextId = registry.nextSegmentId();
            segment = registry.createSegment(nextId);
            log.debug("Rolled over WAL to segment {}.", nextId);
        }
    }

    private void ensureOpen() {
        if (closed)
            throw new IllegalStateException("Operation not permitted on a closed WAL.");
    }

    @Override
    public boolean isOpen() {
        return !closed;
    }

    @Override
    public void close() throws IOException {
        synchronized (lock) {
            if (closed)
                return;
            closed = true;
            flushPage();
            segment.force();
            segment.close();
        }
    }
}