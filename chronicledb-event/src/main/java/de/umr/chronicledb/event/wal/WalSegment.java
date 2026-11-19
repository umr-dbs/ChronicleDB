package de.umr.chronicledb.event.wal;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * A single append-only WAL segment file, backed by a {@link FileChannel}
 * positioned at the end for writing. Reading of a segment during recovery is
 * done separately (see {@link WalReplay}) so that this class stays focused on
 * the write path.
 */
class WalSegment implements Closeable {

    private final long id;
    private final Path path;
    private final FileChannel channel;

    private WalSegment(long id, Path path, FileChannel channel) {
        this.id = id;
        this.path = path;
        this.channel = channel;
    }

    /**
     * Opens (creating if necessary) the segment at {@code path} for appending,
     * positioning the channel at the current end of the file.
     */
    static WalSegment openForAppend(long id, Path path) throws IOException {
        FileChannel channel = FileChannel.open(path,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.READ);
        channel.position(channel.size());
        return new WalSegment(id, path, channel);
    }

    /** Appends all remaining bytes of {@code data} to the segment. */
    void append(ByteBuffer data) throws IOException {
        while (data.hasRemaining())
            channel.write(data);
    }

    /** Forces buffered writes (and file metadata) to durable storage. */
    void force() throws IOException {
        channel.force(true);
    }

    /** @return The current size of the segment in bytes. */
    long size() throws IOException {
        return channel.size();
    }

    long id() {
        return id;
    }

    Path path() {
        return path;
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
