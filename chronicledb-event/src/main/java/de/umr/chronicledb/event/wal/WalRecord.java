package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.common.serialization.Serializer;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.LongFunction;
import java.util.zip.CRC32;

/**
 * On-disk framing for a single WAL record. The binary layout is:
 *
 * <pre>
 *   +-----------------+--------------------------------+---------------+
 *   | length : int(4) | payload = tsId(8) + valueBytes | crc32 : int(4)|
 *   +-----------------+--------------------------------+---------------+
 * </pre>
 *
 * where {@code length} counts the payload bytes only and {@code crc32} is
 * computed over the payload. The length prefix plus CRC allow a reader to
 * detect a torn (partially written) trailing record after a crash and to detect
 * bit-level corruption.
 */
final class WalRecord {

    static final int LENGTH_BYTES = Integer.BYTES;
    static final int CRC_BYTES = Integer.BYTES;
    /** Minimum on-disk footprint of a record (length + tsId + crc, empty value). */
    static final int MIN_RECORD_BYTES = LENGTH_BYTES + Long.BYTES + CRC_BYTES;

    private WalRecord() {
    }

    /**
     * The result of decoding a single record.
     *
     * @param <Value> The value type.
     */
    static final class Decoded<Value> {
        final long timeSeriesId;
        final Value value;

        Decoded(long timeSeriesId, Value value) {
            this.timeSeriesId = timeSeriesId;
            this.value = value;
        }
    }

    /**
     * Writes a framed record for the given value into {@code buf} at its current
     * position. On success the buffer's position is advanced past the record. If
     * the buffer does not have enough remaining space, the buffer is left
     * unchanged (position restored) and an empty result is returned.
     *
     * @param buf          The target buffer.
     * @param timeSeriesId The time-series id.
     * @param value        The value to write.
     * @param serializer   The serializer for the value.
     * @return The number of bytes written, or empty on overflow.
     */
    static <Value> OptionalInt write(ByteBuffer buf, long timeSeriesId, Value value, Serializer<Value> serializer) {
        final int start = buf.position();
        try {
            if (buf.remaining() < MIN_RECORD_BYTES)
                throw OVERFLOW;

            buf.position(start + LENGTH_BYTES);          // reserve the length slot
            final int payloadStart = buf.position();
            buf.putLong(timeSeriesId);
            serializer.serialize(value, buf);            // may throw BufferOverflowException
            final int payloadEnd = buf.position();
            final int length = payloadEnd - payloadStart;

            final int crc = crc32(buf, payloadStart, length);
            buf.putInt(crc);                             // may throw BufferOverflowException
            buf.putInt(start, length);                   // backfill the length (absolute write)

            return OptionalInt.of((payloadEnd + CRC_BYTES) - start);
        } catch (BufferOverflowException overflow) {
            buf.position(start);                         // leave the buffer untouched on overflow
            return OptionalInt.empty();
        }
    }

    /**
     * Reads one framed record from {@code src} at its current position. On
     * success the position is advanced past the record. If the remaining bytes
     * do not contain a complete, CRC-valid record (torn tail or corruption), the
     * position is restored and {@code null} is returned.
     *
     * @param src              The source buffer.
     * @param serializerFor    Resolves a value serializer from a time-series id.
     * @param maxRecordLength  Sanity bound for a record's payload length.
     * @param <Value>          The value type.
     * @return The decoded record, or {@code null} at end-of-data / on a torn or
     *         corrupt record.
     */
    static <Value> Decoded<Value> read(ByteBuffer src,
                                       LongFunction<Serializer<Value>> serializerFor,
                                       int maxRecordLength) {
        final int recordStart = src.position();

        if (src.remaining() < LENGTH_BYTES) {
            src.position(recordStart);
            return null;
        }
        final int length = src.getInt();
        if (length < Long.BYTES || length > maxRecordLength) {
            src.position(recordStart);
            return null;
        }
        if (src.remaining() < length + CRC_BYTES) {      // incomplete trailing record
            src.position(recordStart);
            return null;
        }

        final int payloadStart = src.position();
        final int storedCrc = src.getInt(payloadStart + length);
        final int actualCrc = crc32(src, payloadStart, length);
        if (storedCrc != actualCrc) {                    // torn / corrupt record
            src.position(recordStart);
            return null;
        }

        final long timeSeriesId = src.getLong();
        final Serializer<Value> serializer = serializerFor.apply(timeSeriesId);
        if (serializer == null) {
            src.position(recordStart);
            return null;
        }
        final Value value;
        try {
            value = serializer.deserialize(src);
        } catch (BufferUnderflowException e) {
            src.position(recordStart);
            return null;
        }
        // Robustly skip to the byte after the CRC, regardless of how many bytes
        // the value serializer consumed.
        src.position(payloadStart + length + CRC_BYTES);
        return new Decoded<>(timeSeriesId, value);
    }

    /** Computes the CRC32 over {@code [offset, offset+length)} of {@code buf} without disturbing it. */
    static int crc32(ByteBuffer buf, int offset, int length) {
        final ByteBuffer dup = buf.duplicate();
        dup.limit(offset + length);
        dup.position(offset);
        final CRC32 crc = new CRC32();
        crc.update(dup);
        return (int) crc.getValue();
    }

    /**
     * Shared overflow instance. Overflows are an expected control-flow signal
     * here (page full), so we avoid the cost of building a stack trace each time.
     */
    private static final BufferOverflowException OVERFLOW = new BufferOverflowException();
}
