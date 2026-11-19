package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.event.schema.EventSchema;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A segment-file based write-ahead log for {@link SystemTimeEvent}s.
 *
 * <p>Each inserted event is framed and appended to an append-only stream of
 * rolling {@code <name>.<id>.wal} segment files before it is applied to the
 * event store's primary index. Records buffer in an in-memory page and are
 * flushed once the page is full (durability model: <em>flush on page-full /
 * checkpoint</em>); {@link #checkpoint()} additionally fsyncs the active
 * segment. After a crash, {@link #replay(WalReplay.Handler)} reads back every
 * complete record in append order so the store can re-apply the events that
 * were accepted but not yet persisted.
 */
public class WriteAheadLog implements Wal<Long, SystemTimeEvent> {

    private static final Logger log = LogManager.getLogger();

    /**
     * Time-series id used when a WAL backs a single event store/stream. The
     * store logs every event under this id.
     */
    public static final long DEFAULT_TIME_SERIES_ID = 0L;

    /**
     * Receives each record recovered during {@link #replay(RecordHandler)}, in
     * append order. Public so callers in other packages (e.g., the store loader)
     * can drive recovery.
     */
    @FunctionalInterface
    public interface RecordHandler {
        void handle(long timeSeriesId, SystemTimeEvent event) throws IOException;
    }

    /**
     * One entry of a {@link #writeBatch(List) batch}: an event together with the
     * series id it belongs to.
     */
    public static final class BatchEntry {
        final long timeSeriesId;
        final SystemTimeEvent event;

        public BatchEntry(long timeSeriesId, SystemTimeEvent event) {
            this.timeSeriesId = timeSeriesId;
            this.event = event;
        }
    }

    private final WalConfig<SystemTimeKey, SystemTimeEvent> config;
    private final WalWriter<SystemTimeKey, SystemTimeEvent> writer;

    private final Object closeLock = new Object();
    private volatile boolean closed = false;

    public WriteAheadLog(WalConfig<SystemTimeKey, SystemTimeEvent> config) throws IOException {
        this.config = config;
        this.writer = new WalWriter<>(config);
    }

    /**
     * Builds a WAL for a single stream from its event schema, using default page
     * and segment sizes. The value serializer is the same schema-compiled
     * serializer the primary index uses, so replayed events are byte-identical.
     *
     * @param directory The WAL directory.
     * @param name      The WAL name (segment-file prefix); typically the stream name.
     * @param schema    The event schema.
     */
    public static WriteAheadLog forSchema(Path directory, String name, EventSchema schema) throws IOException {
        WalConfig<SystemTimeKey, SystemTimeEvent> config =
                WalConfig.forSingleSeries(directory, name, DEFAULT_TIME_SERIES_ID, descriptionFor(schema));
        return new WriteAheadLog(config);
    }

    /**
     * Creates a WAL that can hold events from many streams, each identified by a
     * numeric series id. No series are registered initially; call
     * {@link #registerSeries(long, EventSchema)} for each stream (both when
     * creating a stream and when reopening one on startup) before inserting or
     * replaying its events. Intended for a single shared, engine-wide log.
     *
     * @param directory The WAL directory.
     * @param name      The WAL name / segment-file prefix.
     */
    public static WriteAheadLog createEmpty(Path directory, String name) throws IOException {
        WalConfig<SystemTimeKey, SystemTimeEvent> config = new WalConfig<>(
                directory, name, WalConfig.DEFAULT_SEGMENT_SIZE, WalConfig.DEFAULT_PAGE_SIZE, false,
                new ConcurrentHashMap<>());
        return new WriteAheadLog(config);
    }

    /**
     * Registers (or replaces) the schema used to (de-)serialize events for the
     * given series id. Must be called before events for that series are inserted
     * or replayed. Thread-safe.
     *
     * @param seriesId The numeric series id (e.g., one per stream).
     * @param schema   The event schema of that series.
     */
    public void registerSeries(long seriesId, EventSchema schema) {
        config.getTimeSeriesConfig().put(seriesId, descriptionFor(schema));
    }

    private static IndexValueDescription<SystemTimeKey, SystemTimeEvent> descriptionFor(EventSchema schema) {
        return new IndexValueDescription<>(
                SystemTimeKey::new,
                SystemTimeKeySerializer.INSTANCE,
                SystemTimeEventSerializer.create(schema),
                SystemTimeEventSerializer::extractKey);
    }

    @Override
    public void insert(long timeSeriesId, SystemTimeEvent value) throws IllegalStateException, IOException {
        ensureOpen();
        writer.append(timeSeriesId, value);
    }

    /**
     * Serializes the whole batch into a single buffer and appends it to the WAL
     * in one write, preserving the given order. Intended for group commit: the
     * caller gathers a batch of events (e.g. drained from a queue) and calls this
     * once per batch. It does <em>not</em> fsync — follow with {@link #checkpoint()}
     * to make the batch durable.
     *
     * @param batch The events to log, each with its series id, in append order.
     */
    public void writeBatch(List<BatchEntry> batch) throws IllegalStateException, IOException {
        ensureOpen();
        if (batch.isEmpty())
            return;
        writer.appendBatch(serializeBatch(batch));
    }

    /** Frames every entry of the batch back-to-back into one buffer (grown as needed). */
    private ByteBuffer serializeBatch(List<BatchEntry> batch) throws IOException {
        ByteBuffer buf = ByteBuffer.allocate(Math.max(config.getPageSize(), 1024));
        for (BatchEntry entry : batch) {
            Serializer<SystemTimeEvent> serializer = config.descriptionFor(entry.timeSeriesId).getValueSerializer();
            while (!WalRecord.write(buf, entry.timeSeriesId, entry.event, serializer).isPresent()) {
                if (buf.capacity() > (1 << 30))   // same 1 GiB guard as WalWriter.writeOversizedRecord
                    throw new IOException("WAL batch exceeds 1 GiB; refusing to write.");
                buf = grow(buf);   // record didn't fit in the remaining space; enlarge and retry
            }
        }
        buf.flip();
        return buf;
    }

    /** @return a buffer of double the capacity holding the same already-written bytes. */
    private static ByteBuffer grow(ByteBuffer buf) {
        ByteBuffer bigger = ByteBuffer.allocate(buf.capacity() * 2);
        buf.flip();
        bigger.put(buf);
        return bigger;
    }

    @Override
    public void checkpoint() throws IOException {
        ensureOpen();
        writer.checkpoint();
    }

    @Override
    public void discard() throws IOException {
        ensureOpen();
        writer.discardAll();
    }

    /**
     * Replays every complete record of this WAL, in append order, into the given
     * handler. Intended to be called during recovery before any new inserts.
     *
     * @param handler Receives each recovered {@code (timeSeriesId, event)}.
     * @return The number of records replayed.
     */
    public long replay(RecordHandler handler) throws IOException {
        long count = WalReplay.replay(config, handler::handle);
        if (count > 0)
            log.info("Replayed {} record(s) from WAL '{}'.", count, config.getName());
        return count;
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
        synchronized (closeLock) {
            if (closed)
                return;
            closed = true;
            writer.close();
        }
    }
}
