package de.umr.chronicledb.event.wal;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages the set of {@code <name>.<id>.wal} segment files that make up a WAL
 * within a single directory: discovering existing segments in id order,
 * allocating the next segment id (crash-safe, based on the highest existing
 * id), creating/opening segments, and deleting them on {@link WriteAheadLog#discard()}.
 */
class WalSegmentRegistry {

    private static final String SUFFIX = ".wal";

    private final Path directory;
    private final String name;
    private final String prefix;

    WalSegmentRegistry(Path directory, String name) throws IOException {
        this.directory = directory;
        this.name = name;
        this.prefix = name + ".";
        Files.createDirectories(directory);
    }

    /** @return The path of the segment file with the given id. */
    Path pathFor(long id) {
        return directory.resolve(name + "." + id + SUFFIX);
    }

    /** @return All existing segment ids in this directory, sorted ascending. */
    List<Long> listSegmentIds() throws IOException {
        List<Long> ids = new ArrayList<>();
        if (!Files.isDirectory(directory))
            return ids;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, name + ".*" + SUFFIX)) {
            for (Path p : stream) {
                Long id = parseId(p.getFileName().toString());
                if (id != null)
                    ids.add(id);
            }
        }
        Collections.sort(ids);
        return ids;
    }

    /**
     * @return The id to use for the next new segment: one past the highest
     *         existing id, or 0 if there are none.
     */
    long nextSegmentId() throws IOException {
        long max = -1;
        for (long id : listSegmentIds())
            max = Math.max(max, id);
        return max + 1;
    }

    /**
     * Opens the highest-numbered existing segment for appending, or creates a
     * fresh segment (id 0) if none exist yet.
     */
    WalSegment openOrCreateActive() throws IOException {
        List<Long> ids = listSegmentIds();
        long id = ids.isEmpty() ? 0 : ids.get(ids.size() - 1);
        return WalSegment.openForAppend(id, pathFor(id));
    }

    /** Creates and opens a brand-new segment with the given id. */
    WalSegment createSegment(long id) throws IOException {
        return WalSegment.openForAppend(id, pathFor(id));
    }

    /** Deletes every segment file belonging to this WAL. */
    void deleteAllSegments() throws IOException {
        for (long id : listSegmentIds())
            Files.deleteIfExists(pathFor(id));
    }

    private Long parseId(String fileName) {
        if (!fileName.startsWith(prefix) || !fileName.endsWith(SUFFIX))
            return null;
        String middle = fileName.substring(prefix.length(), fileName.length() - SUFFIX.length());
        try {
            return Long.parseLong(middle);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
