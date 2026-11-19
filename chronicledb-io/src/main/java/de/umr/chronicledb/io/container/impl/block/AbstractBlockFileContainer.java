package de.umr.chronicledb.io.container.impl.block;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import de.umr.chronicledb.io.util.IOUtil;

/**
 * Basic implementation of a container for storing {@link Block blocks} of fixed size.
 */
public abstract class AbstractBlockFileContainer implements Container {

	private static final Logger	log					= LogManager.getLogger();

	private static final byte	CLEAN_SHUTDOWN		= (byte) 1;

	private static final int	BITMAP_BLOCK_SIZE	= 1024 * 1024;

	private final Object		closeLock			= new Object();
	private volatile boolean	closed				= false;

	private final int			blockSize;
	private final BlockFactory	blockFactory;

	private final Path			dir;

	private final String		name;

	private final Path			dataFile;
	private final Path			updatedFile;
	private final Path			freespaceFile;
	private final Path			shutdownFile;

	/** The id-sequence */
	private final AtomicLong	idSequence;

	/** The list of free, unused blocks */
	private final Deque<Long>	freespace;

	/** The set of currently reserved ids */
	private final Set<Long>		reserved;

	private RawBlockIO			io					= null;
	private PersistentBitmap	updated				= null;
	private FileChannel			freespaceChannel	= null;
	private FileChannel			shutdownChannel		= null;

	/**
	 * Creates a new instance from the given spec.
	 * 
	 * @param directory
	 *            The directory the files will be stored in.
	 * @param name
	 *            The name of this container. All files will be prefixed with
	 *            this name, hence the name must be unique within a directory.
	 * @param blockSize
	 *            The blockSize in bytes.
	 * @param directIO
	 *            Flag indicating whether to use direct I/O.
	 * @param blockFactory
	 *            The factory to create new blocks.
	 * @throws IOException
	 *             On any error while creating the container.
	 */
	protected AbstractBlockFileContainer(Path directory, String name, int blockSize, boolean directIO, BlockFactory blockFactory)
		throws IOException {
		log.info("Opening BlockFileContainer at {}. BlockSize: {}, directIO: {}", directory, blockSize, directIO);

		this.blockSize = blockSize;
		this.blockFactory = blockFactory;
		this.dir = directory;
		this.name = name;

		if ( !Files.isDirectory(dir) ) {
			log.info("Creating container directory at {}.", directory);
			Files.createDirectories(dir);
		}

		this.dataFile = dir.resolve(name + ".fcd");
		this.updatedFile = dir.resolve(name + ".fcu");
		this.freespaceFile = dir.resolve(name + ".fcf");
		this.shutdownFile = dir.resolve(name + ".fcs");

		try {
			this.shutdownChannel = FileChannel.open(shutdownFile, StandardOpenOption.CREATE, StandardOpenOption.READ,
				StandardOpenOption.WRITE, StandardOpenOption.SYNC);
			this.shutdownChannel.tryLock();

			this.freespaceChannel = FileChannel.open(freespaceFile, StandardOpenOption.CREATE, StandardOpenOption.READ,
				StandardOpenOption.WRITE, StandardOpenOption.SYNC);
			this.freespaceChannel.tryLock();

			this.io = new FileChannelBlockIO(dataFile, blockSize, directIO);
			this.updated = new PersistentBitmap(updatedFile, BITMAP_BLOCK_SIZE);
			this.idSequence = new AtomicLong(updated.getMaxSetBitOnOpen());
			this.freespace = new ArrayDeque<>();
			this.reserved = ConcurrentHashMap.newKeySet();

			// Easy recovery
			if ( wasCleanShutdown(shutdownChannel) ) {
				loadFreespaceList(freespaceChannel, freespace, blockSize);
			}
			// Hard way recovery
			else {
				for (long id = 0L; id <= updated.getMaxSetBitOnOpen(); id++) {
					if ( !updated.isSet(id) )
						freespace.add(id);
				}
			}
			unsetCleanShutdown(shutdownChannel);
		}
		catch (OverlappingFileLockException | IOException ioex) {
			IOUtil.closeSilently(shutdownChannel);
			IOUtil.closeSilently(freespaceChannel);
			IOUtil.closeSilently(io);
			IOUtil.closeSilently(updated);
			throw new IOException(String.format("Error opening BlockFileContainer at %s", dir), ioex);
		}
	}

	private static void loadFreespaceList(FileChannel channel, Deque<Long> freespace, int blockSize)
		throws IOException {
		ByteBuffer buffer = ByteBuffer.allocate(Math.max(blockSize / Long.BYTES * Long.BYTES, Long.BYTES));
		channel.position(0);
		while (channel.read(buffer) >= 0) {
			if ( !buffer.hasRemaining() ) {
				buffer.flip();
				while (buffer.hasRemaining())
					freespace.add(buffer.getLong());
				buffer.rewind();
			}
		}
		buffer.flip();
		while (buffer.hasRemaining())
			freespace.add(buffer.getLong());
	}

	private static boolean wasCleanShutdown(FileChannel shutdownChannel) throws IOException {
		ByteBuffer read = ByteBuffer.allocate(1);
		shutdownChannel.read(read, 0);
		return read.position() == 1 && read.get(0) == CLEAN_SHUTDOWN;
	}

	private static void unsetCleanShutdown(FileChannel shutdownChannel) throws IOException {
		shutdownChannel.truncate(0);
	}

	private void setCleanShutdown() throws IOException {
		ByteBuffer write = ByteBuffer.allocate(1);
		write.put(0, CLEAN_SHUTDOWN);
		shutdownChannel.write(write, 0);
	}

	private void writeFreespace() throws IOException {
		freespaceChannel.truncate(freespace.size() * Long.BYTES);
		ByteBuffer buffer = ByteBuffer.allocate(Math.max(blockSize / Long.BYTES * Long.BYTES, Long.BYTES));

		freespaceChannel.position(0);
		for (Long id : freespace) {
			buffer.putLong(id);
			if ( !buffer.hasRemaining() ) {
				buffer.flip();
				while (buffer.hasRemaining())
					freespaceChannel.write(buffer);
				buffer.rewind();
			}
		}
		buffer.flip();
		while (buffer.hasRemaining())
			freespaceChannel.write(buffer);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean isOpen() {
		return !closed;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final void close() throws IOException {
		synchronized (closeLock) {
			if ( closed )
				return;
			closed = true;
			doClose();
		}
	}

	protected void doClose() throws IOException {
		io.close();
		updated.close();
		writeFreespace();
		this.freespaceChannel.close();
		setCleanShutdown();
		this.shutdownChannel.close();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserve() throws IllegalStateException {
		ensureOpen();
		Long result;
		synchronized (freespace) {
			result = freespace.poll();
		}
		if ( result == null ) {
			result = idSequence.incrementAndGet();
		}
		reserved.add(result);

		if ( log.isDebugEnabled() ) {
			log.debug("Reserved new ID: {}", result);
		}
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException, IOException {
		ensureOpen();
		validateId("Contains", id, false);

		if ( log.isDebugEnabled() ) {
			log.debug("Checking containment of block {}.", id);
		}

		return id <= idSequence.get() && updated.isSet(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException, IOException {
		ensureOpen();
		validateId("IsUpdateable", id, false);

		if ( log.isDebugEnabled() ) {
			log.debug("Checking if block {} may be updated.", id);
		}

		return id <= idSequence.get() && (updated.isSet(id) || reserved.contains(id));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException, IOException {
		ensureOpen();
		validateId("Get", id, false);

		if ( log.isDebugEnabled() ) {
			log.debug("Reading block {}.", id);
		}

		if ( id > idSequence.get() || !updated.isSet(id) )
			return Optional.empty();

		Block result = blockFactory.create(blockSize);
		io.readBlock(id, result);
		return Optional.of(result);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(long id, Block value) throws IllegalStateException, IOException {
		ensureOpen();
		validateId("Update", id, true);
		ByteBuffer bytes = value.getBytes();
		boolean upd;

		if ( log.isDebugEnabled() ) {
			log.debug("Updating block {}.", id);
		}

		if ( value.getSize() != blockSize ) {
			throw new IllegalArgumentException(
				String.format("Update failed (id: %d). Invalid block size. Expected: %d, actual: %d.", id, blockSize,
					value.getSize()));
		}
		else if ( bytes.remaining() != value.getSize() ) {
			throw new IllegalArgumentException(
				String.format("Update failed (id: %d). Size (%d) and remaining bytes (%d) of given block differ.", id,
					value.getSize(),
					bytes.remaining()));
		}
		// Neither reserved nor previously written
		else if ( !(upd = updated.isSet(id)) && !reserved.contains(id) ) {
			throw new IllegalArgumentException(String.format("Update failed. Unknown ID: %d.", id));
		}

		io.writeBlock(id, bytes);

		// Set bits if required
		if ( !upd ) {
			updated.set(id);
			reserved.remove(id);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void remove(long id) throws IllegalStateException, IOException {
		ensureOpen();
		validateId("Remove", id, true);

		if ( log.isDebugEnabled() ) {
			log.debug("Removing block {}.", id);
		}

		if ( !updated.isSet(id) )
			throw new IllegalArgumentException(
				String.format("Remove failed (id: %d). No data stored for this id. ", id));

		updated.unset(id);

		// Add to free-space
		if ( id != idSequence.compareAndExchange(id, id - 1) ) {
			synchronized (freespace) {
				freespace.add(id);
			}
		}
	}

	/**
	 * Deletes this container (i.e., all files belonging to it). This operation
	 * is only possible if the container is closed.
	 * 
	 * @throws IllegalStateException
	 *             If this operation is performed on an open container.
	 * @throws IOException
	 *             On any error deleting the files.
	 */
	public void delete() throws IllegalStateException, IOException {
		synchronized (closeLock) {
			if ( !closed )
				throw new IllegalStateException("Delete failed. Only possible if closed.");
		}

		if ( log.isDebugEnabled() ) {
			log.info("Deleting BlockFileContainer {} at {}.", name, dir);
		}

		for (Path file : getAssociatedFiles()) {
			Files.deleteIfExists(file);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds()  {

		return new Iterator<>() {

			private long nextId = -1L;
			private Long next = computeNext();

			/**
			 * {@inheritDoc}
			 */
			@Override
			public boolean hasNext() {
				return next != null;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public Long next() {
				Long result = next;
				next = computeNext();
				return result;
			}

			private Long computeNext() {
				for (nextId++; nextId <= idSequence.get(); nextId++) {
					try {
						if (updated.isSet(nextId))
							return nextId;
					} catch (IOException ex) {
						throw new WrappingIOException(String.format("Error checking id %d.", nextId), ex);
					}
				}
				return null;
			}
		};
	}

	/**
	 * @return All files associated with this container.
	 */
	public List<Path> getAssociatedFiles() {
		return Arrays.asList(dataFile, updatedFile, freespaceFile, shutdownFile);
	}

	/**
	 * @return The path to the actual data file (i.e., the file where blocks are
	 *         stored).
	 */
	public Path getDataFilePath() {
		return dataFile;
	}

	/**
	 * Ensures that the container is open.
	 * 
	 * @throws IllegalStateException
	 *             If this container is closed already.
	 */
	private void ensureOpen() {
		if ( closed )
			throw new IllegalStateException("Operation not permitted on closed BlockFileContainer.");
	}

	/**
	 * Validates the given id.
	 * 
	 * @param caller
	 *            The name of the calling method.
	 * @param id
	 *            The id to validate.
	 * @throws IllegalArgumentException
	 *             if the given id is invalid (i.e., negative or not
	 *             present/reserved).
	 */

	private void validateId(String caller, long id, boolean checkUpper) {
		if ( id < 0 || (checkUpper && id > idSequence.get()) ) {
			throw new IllegalArgumentException(String.format("%s failed. Invalid ID: %d.", caller, id));
		}
	}
}
