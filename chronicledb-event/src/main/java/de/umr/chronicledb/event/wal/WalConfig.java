package de.umr.chronicledb.event.wal;

import de.umr.chronicledb.index.IndexValueDescription;
import lombok.Getter;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Configuration of a segment-file based {@link WriteAheadLog}.
 *
 * <p>The WAL stores records as an append-only stream inside rolling
 * {@code <name>.<id>.wal} segment files within {@link #getDirectory() directory}.
 * Records are accumulated in an in-memory page of {@link #getPageSize() pageSize}
 * bytes and flushed to the active segment once the page is full (or on an
 * explicit {@link WriteAheadLog#checkpoint() checkpoint}). A new segment is
 * started once the active one reaches {@link #getSegmentSizeBytes() segmentSizeBytes}.
 *
 * @param <Key>   The index key type.
 * @param <Value> The logged value type.
 */
@Getter
public class WalConfig<Key, Value> {

    /** Default in-memory page (flush unit) size: 64 KiB. */
    public static final int DEFAULT_PAGE_SIZE = 64 * 1024;

    /** Default segment file size before rolling over: 64 MiB. */
    public static final long DEFAULT_SEGMENT_SIZE = 64L * 1024 * 1024;

    /** The directory holding the WAL segment files. */
    private final Path directory;

    /** The unique name of the WAL (used as the segment-file prefix). */
    private final String name;

    /** Size in bytes of a segment file before a new one is started. */
    private final long segmentSizeBytes;

    /** Size in bytes of the in-memory page that buffers records before a flush. */
    private final int pageSize;

    /** If {@code true}, fsync the active segment after every page flush. */
    private final boolean fsyncOnFlush;

    /** Maps a time-series id to the description used to (de-)serialize its values. */
    private final Map<Long, IndexValueDescription<Key, Value>> timeSeriesConfig;

    public WalConfig(Path directory,
                     String name,
                     long segmentSizeBytes,
                     int pageSize,
                     boolean fsyncOnFlush,
                     Map<Long, IndexValueDescription<Key, Value>> timeSeriesConfig) {
        this.directory = directory; // Objects.requireNonNull(directory, "directory");
        this.name = name; // Objects.requireNonNull(name, "name");
        if (segmentSizeBytes <= 0)
            throw new IllegalArgumentException("segmentSizeBytes must be > 0");
        if (pageSize <= 16)
            throw new IllegalArgumentException("pageSize must be > 16");
        this.segmentSizeBytes = segmentSizeBytes;
        this.pageSize = pageSize;
        this.fsyncOnFlush = fsyncOnFlush;
        this.timeSeriesConfig = Objects.requireNonNull(timeSeriesConfig, "timeSeriesConfig");
    }

    /**
     * Convenience factory for a WAL covering a single time series, using default
     * page/segment sizes.
     *
     * @param directory   The WAL directory.
     * @param name        The WAL name / segment-file prefix.
     * @param timeSeriesId The single time-series id.
     * @param description The value description for that time series.
     */
    public static <Key, Value> WalConfig<Key, Value> forSingleSeries(
            Path directory, String name, long timeSeriesId, IndexValueDescription<Key, Value> description) {
        Map<Long, IndexValueDescription<Key, Value>> map = new HashMap<>();
        map.put(timeSeriesId, description);
        return new WalConfig<>(directory, name, DEFAULT_SEGMENT_SIZE, DEFAULT_PAGE_SIZE, false, map);
    }

    /**
     * @param timeSeriesId The time-series id.
     * @return The value description registered for the given id.
     * @throws IllegalArgumentException If no description is registered for the id.
     */
    public IndexValueDescription<Key, Value> descriptionFor(long timeSeriesId) {
        IndexValueDescription<Key, Value> desc = timeSeriesConfig.get(timeSeriesId);
        if (desc == null)
            throw new IllegalArgumentException("No WAL value description registered for time-series id " + timeSeriesId);
        return desc;
    }
}
