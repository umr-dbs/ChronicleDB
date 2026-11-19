package de.umr.chronicledb.io.util;

import de.umr.chronicledb.common.util.WrappingIOException;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * Utility to for working with {@link FileChannel} file channels.
 */
public class IOUtil {

	/**
	 * Not constructable
	 */
	private IOUtil() {
	}

	/**
	 * Writes all remaining bytes of the given buffer to the given channel,
	 * starting at the given position in the file.
	 * 
	 * @param channel
	 *            The channel to write to
	 * @param buffer
	 *            The data to write
	 * @param position
	 *            The position in the file to start writing at
	 * @throws IOException
	 *             On any error while writing to the file
	 */
	public static void writeFully(FileChannel channel, ByteBuffer buffer, long position) throws IOException {
		while (buffer.hasRemaining())
			position += channel.write(buffer, position);
	}

	/**
	 * Reads exactly {@link ByteBuffer#remaining()} bytes from the given channel
	 * into the given buffer, starting at the given position in the file. If
	 * less bytes are available, an {@link IOException} is thrown.
	 * 
	 * @param channel
	 *            The channel to read from
	 * @param buffer
	 *            The buffer to store the data in
	 * @param position
	 *            The position in the file to start reading at
	 * @throws IOException
	 *             If the file contains less bytes than expected or an IO error
	 *             occurs while reading from the file
	 */
	public static void readFully(FileChannel channel, ByteBuffer buffer, long position) throws IOException {
		int read = 0;
		while (buffer.hasRemaining() && read >= 0) {
			position += read;
			read = channel.read(buffer, position);
		}
		if ( buffer.hasRemaining() )
			throw new EOFException("Reached end of file before buffer was filled.");
	}

	/**
	 * Deletes the given directory recursively
	 * 
	 * @param dir
	 *            The directory to delete
	 * @throws IOException
	 *             On any error deleting the given directory
	 */
	public static void deleteDirectoryRecursively(final Path dir) throws IOException {
		try {
			if (Files.exists(dir)) {
				Files.walk(dir).sorted(Comparator.reverseOrder()).forEach(t -> {
					try {
						Files.delete(t);
					} catch (final IOException e) {
						throw new WrappingIOException(e);
					}
				});
			}
		} catch ( WrappingIOException wio ) {
			throw wio.getCause();
		}
	}

	/**
	 * Silently closes the given closeable. Every exception is swallowed.
	 * 
	 * @param c
	 *            The item to close
	 */
	public static void closeSilently(Closeable c) {
		try {
			if ( c != null )
				c.close();
		}
		catch (IOException ioex) {
			// Nothing
		}
	}

}
