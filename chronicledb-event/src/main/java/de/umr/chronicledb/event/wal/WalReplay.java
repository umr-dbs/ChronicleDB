package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.index.IndexValueDescription;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.List;
import java.util.function.LongFunction;

/**
 * Reads the records of a WAL back in append order during recovery. Segments are
 * visited in ascending id order and decoded record-by-record. Decoding of a
 * segment stops at the first incomplete or CRC-invalid record: for the last
 * segment this is the expected torn tail of a crashed write; for an earlier
 * segment it indicates corruption and is logged.
 *
 * @param <Key>   The index key type.
 * @param <Value> The logged value type.
 */
final class WalReplay<Key, Value> {

    private static final Logger log = LogManager.getLogger();

    /** Hard sanity bound for a single record's payload length (1 GiB). */
    private static final int MAX_RECORD_LENGTH = 1 << 30;

    /** Receives each recovered record in append order. */
    interface Handler<Value> {
        void handle(long timeSeriesId, Value value) throws IOException;
    }

    private WalReplay() {
    }

    /**
     * Replays every complete record of the WAL described by {@code config} into
     * the given handler, in append order.
     *
     * @return The number of records replayed.
     */
    static <Key, Value> long replay(WalConfig<Key, Value> config, Handler<Value> handler) throws IOException {
        WalSegmentRegistry registry = new WalSegmentRegistry(config.getDirectory(), config.getName());
        List<Long> ids = registry.listSegmentIds();

        final LongFunction<Serializer<Value>> serializerFor = tsId -> {
            IndexValueDescription<Key, Value> desc = config.getTimeSeriesConfig().get(tsId);
            return desc == null ? null : desc.getValueSerializer();
        };

        long total = 0;
        for (int s = 0; s < ids.size(); s++) {
            final long id = ids.get(s);
            final boolean isLast = (s == ids.size() - 1);
            final byte[] raw = Files.readAllBytes(registry.pathFor(id));
            final ByteBuffer buf = ByteBuffer.wrap(raw);

            while (true) {
                WalRecord.Decoded<Value> decoded = WalRecord.read(buf, serializerFor, MAX_RECORD_LENGTH);
                if (decoded == null)
                    break;
                handler.handle(decoded.timeSeriesId, decoded.value);
                total++;
            }

            if (buf.hasRemaining() && !isLast) {
                log.warn("WAL segment {} has {} trailing bytes that could not be decoded; "
                                + "possible corruption in a non-final segment.",
                        registry.pathFor(id), buf.remaining());
            } else if (buf.hasRemaining()) {
                log.info("Ignoring {} bytes of an incomplete trailing record in the final WAL segment {}.",
                        buf.remaining(), registry.pathFor(id));
            }
        }
        return total;
    }
}
