package de.umr.chronicledb.io.raw.impl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.sun.nio.file.ExtendedOpenOption;

import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.util.IOUtil;

/**
 * {@link FileChannel} based implementation of the {@link RawBlockIO} interface.
 */
public final class FileChannelBlockIO implements RawBlockIO {

	private static final Logger	log	= LogManager.getLogger();

	private final int			blockSize;

	private final Path			filePath;

	private final FileChannel	channel;

	/**
	 * Creates a new BlockFileIO for the given file path. If the file does not
	 * exist, it is created. Otherwise the existing file is opened.
	 * 
	 * @param filePath
	 *            The path to the file
	 * @param blockSize
	 *            The block size to use
	 * @param directIO
	 *            Use true for direct I/O, false otherwise
	 * @throws IOException
	 *             on any error while opening the file.
	 */
	public FileChannelBlockIO(Path filePath, int blockSize, boolean directIO) throws IOException {
		this.blockSize = blockSize;
		this.filePath = filePath;

		List<OpenOption> opts =
			new ArrayList<>(List.of(StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE));
		if ( directIO )
			opts.add(ExtendedOpenOption.DIRECT);

		log.info("Opening BlockFileIO, path: {}, blockSize: {}, direct I/O: {}.", filePath, blockSize, directIO);

		this.channel = FileChannel.open(filePath, opts.toArray(new OpenOption[0]));

		try {
			this.channel.tryLock();

			long length = this.channel.size();
			if ( length % this.blockSize != 0 ) {
				throw new IOException(String.format("File length (%d) is not aligned with block-size (%d) for file: %s",
					length, blockSize, filePath));
			}
		}
		catch (OverlappingFileLockException | IOException ioex) {
			this.channel.close();
			throw new IOException(String.format("Error opening BlockFileIO at %s", filePath), ioex);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void truncate(long firstBlock) throws IOException {
		ensureOpen();
		if ( firstBlock < 0L )
			throw new IllegalArgumentException(String.format("Truncate failed. Invalid BlockID: %d.", firstBlock));
		if ( log.isDebugEnabled() ) {
			log.debug("Truncating file {} to {} blocks.", filePath, firstBlock);
		}
		channel.truncate(firstBlock * blockSize);

	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void clear() throws IOException {
		ensureOpen();
		truncate(0);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void writeBlock(long blockId, ByteBuffer data) throws IOException {
		ensureOpen();
		if ( blockId < 0L )
			throw new IllegalArgumentException(String.format("Write failed. Invalid BlockID: %d.", blockId));
		else if ( data.remaining() != blockSize )
			throw new IOException(
				String.format("Write failed. Buffer must provide exactly %d bytes, but offers %d bytes.", blockSize,
					data.remaining()));

		if ( log.isDebugEnabled() ) {
			log.debug("Writing block {} to physical position {}, file: {}.", blockId, blockId * blockSize, filePath);
		}

		IOUtil.writeFully(channel, data, blockId * blockSize);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void readBlock(long blockId, ByteBuffer data) throws IOException {
		ensureOpen();
		if ( blockId < 0L )
			throw new IllegalArgumentException(String.format("Read failed. Invalid BlockID: %d.", blockId));
		else if ( data.remaining() != blockSize )
			throw new IOException(
				String.format("Read failed. Buffer must provide exactly %d bytes, but offers %d bytes.", blockSize,
					data.remaining()));

		if ( log.isDebugEnabled() ) {
			log.debug("Reading block {} from physical position {}, file: {}.", blockId, blockId * blockSize, filePath);
		}
		IOUtil.readFully(channel, data, blockId * blockSize);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getBlockSize() {
		return this.blockSize;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long getNumberOfBlocks() throws IOException {
		ensureOpen();
		return this.channel.size() / blockSize;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() throws IOException {
		if ( this.channel.isOpen() ) {
			log.debug("Closing BlockFileIO, path: {}.", filePath);
			this.channel.close();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return this.channel.isOpen();
	}

	/**
	 * @return the filePath
	 */
	public Path getFilePath() {
		return this.filePath;
	}

	private void ensureOpen() {
		if ( !channel.isOpen() )
			throw new IllegalStateException("Cannot operate on closed BlockFileIO.");
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("BlockFileIO [blockSize: %d, filePath: %s]", this.blockSize, this.filePath);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete() throws IOException {
		if ( this.channel.isOpen() )
			throw new IllegalStateException("Delete failed. Only possible if closed.");

		// Wait for close to complete
		this.channel.close();
		Files.deleteIfExists(this.filePath);
	}
}
