package de.umr.chronicledb.io.container.impl.block;

import java.io.IOException;
import java.lang.ref.Cleaner;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileChannel.MapMode;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ConcurrentHashMap;

import de.umr.chronicledb.common.concurrency.FineGrainedMutex;
import de.umr.chronicledb.common.util.CleaningUtil;
import de.umr.chronicledb.common.util.UnsafeAccess;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.chronicledb.io.util.SafeCloseable;

/**
 * A File backed bitmap. This implementation uses MemoryMapped I/O. It always
 * holds a region of {@link #blockSize} bytes in memory and performs
 * manipulations on it. This region is remapped if required. <br>
 * This implementation may be concurrently used by multiple threads.
 */
public class PersistentBitmap implements SafeCloseable {

	/**
	 * Holds the state of a mapped region (i.e., the corresponding
	 * {@link MappedByteBuffer}). This is required in order to force execution
	 * of the buffers {@link Cleaner}. This in turn is required to ensure the OS
	 * releases the mapped region and grants access to the underlying file.
	 */
	static class RegionState implements Runnable {

		private final MappedByteBuffer buffer;

		public RegionState(MappedByteBuffer buffer) {
			this.buffer = buffer;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void run() {
			UnsafeAccess.UNSAFE.invokeCleaner(buffer);
		}
	}

	/**
	 * Represents a file region mapped to main memory.
	 */
	private class MappedRegion {

		/** The offset of the first mapped byte in the data file */
		private final long				mapStart;

		/** The cleanable to release the state */
		private final Cleaner.Cleanable	cleanable;

		/** The cleanable state */
		private final RegionState		state;

		/**
		 * Creates a new MappedRegion instance
		 * 
		 * @param mapStart
		 *            The offset of the first mapped byte in the data file.
		 * @param buffer
		 *            The mapped bytes for this region.
		 */
		public MappedRegion(long mapStart, MappedByteBuffer buffer) {
			this.mapStart = mapStart;
			this.state = new RegionState(buffer);
			this.cleanable = CleaningUtil.getCleaner().register(this, state);
		}

		/**
		 * Checks if the bit for the given id is in this region's range.
		 * 
		 * @param id
		 *            The id of the bit to check.
		 * @return <code>true</code> if the bit for the given id is in this
		 *         region's range, <code>false</code> otherwise.
		 */
		public boolean isNotInMappedRange(long id) {
			long byteId = id / Byte.SIZE;
			return byteId < mapStart || byteId >= (mapStart + blockSize);
		}

		/**
		 * Checks if the bit for the given id is set.
		 * 
		 * @param id The id of the bit to check.
		 * @return <code>true</code> if the corresponding bit is set,
		 *         <code>false</code> otherwise.
		 * @throws IllegalArgumentException
		 *             If the bit for the given id is NOT in this region's
		 *             range.
		 */
		public boolean isSet(long id) throws IllegalArgumentException {
			if (isNotInMappedRange(id))
				throw new IllegalArgumentException(String.format("IsSet failed. ID: %d not in mapped range.", id));

			int localByteId = (int) ((id / Byte.SIZE) - mapStart);
			int bitIdx = (int) (id % Byte.SIZE);
			return (state.buffer.get(localByteId) & ((byte) (1 << bitIdx))) != 0;
		}

		/**
		 * Sets the bit for the given id to 1.
		 * 
		 * @param id
		 *            The id of the bit to set.
		 * @throws IllegalArgumentException
		 *             If the bit for the given id is NOT in this region's
		 *             range.
		 */
		public void set(long id) {
			if (isNotInMappedRange(id))
				throw new IllegalArgumentException(String.format("Set failed. ID: %d not in mapped range.", id));

			final int localByteId = (int) ((id / Byte.SIZE) - mapStart);
			final int bitIdx = (int) (id % Byte.SIZE);
			final long globalByteId = localByteId + mapStart;
			updateMutex.executeAtomically(globalByteId, () -> {
				byte v = state.buffer.get(localByteId);
				v |= ((byte) (1 << bitIdx));
				state.buffer.put(localByteId, v);
			});
		}

		/**
		 * Sets the bit for the given id to 0.
		 * 
		 * @param id
		 *            The id of the bit to unset.
		 * @throws IllegalArgumentException
		 *             If the bit for the given id is NOT in this region's
		 *             range.
		 */
		public void unset(long id) {
			if (isNotInMappedRange(id))
				throw new IllegalArgumentException(String.format("Unset failed. ID: %d not in mapped range.", id));

			final int localByteId = (int) ((id / Byte.SIZE) - mapStart);
			final int bitIdx = (int) (id % Byte.SIZE);
			final long globalByteId = localByteId + mapStart;
			updateMutex.executeAtomically(globalByteId, () -> {
				byte v = state.buffer.get(localByteId);
				v &= ~((byte) (1 << bitIdx));
				state.buffer.put(localByteId, v);
			});
		}

		/**
		 * Closes this region and forces the corresponding
		 * {@link MappedByteBuffer} to be released.
		 */
		public void close() {
			this.cleanable.clean();
		}
	}

	private final FineGrainedMutex<Long>							updateMutex;

	private final int												blockSize;

	private final Path												filePath;

	private final FileChannel										channel;

	private final long												maxSetBitOnOpen;

	private final Object											closeLock	= new Object();

	private volatile boolean										closed		= false;

	private MappedRegion											recent;

	private final ConcurrentHashMap<Long, WeakReference<MappedRegion>>	cache		=
			new ConcurrentHashMap<>();

	/**
	 * Creates a new instance at the given path.
	 * 
	 * @param file
	 *            The path of the data-file
	 * @param blockSize
	 *            the block size to use (i.e., the size of the memory mapped
	 *            region).
	 * @throws IOException
	 *             On any error opening the file.
	 */
	public PersistentBitmap(Path file, int blockSize) throws IOException {
		this.updateMutex = new FineGrainedMutex<>();
		this.blockSize = blockSize;
		this.filePath = file;
		this.channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ,
			StandardOpenOption.WRITE);

		try {
			channel.tryLock();
			long length = this.channel.size();
			if ( length % this.blockSize != 0 ) {
				throw new IOException(String.format(
					"Bitmap is corrupted. File length (%d) is not aligned with block-size (%d) for file: %s", length,
					blockSize, file));
			}
			truncate(channel, blockSize);
			this.maxSetBitOnOpen = computeMaxSetBit(channel, blockSize);

			this.recent = new MappedRegion(0, channel.map(MapMode.READ_WRITE, 0L, blockSize));
			this.cache.put(0L, new WeakReference<>(this.recent));
		}
		catch (OverlappingFileLockException | IOException e) {
			this.channel.close();
			throw new IOException(String.format("Could not open bitmap file at %s.", file), e);
		}
	}

	/**
	 * Computes the maximum set bit index. I.e. the maximum id for which a call
	 * to {@link #isSet(long)} would return true.
	 * 
	 * @param channel
	 *            The underlying file channel.
	 * @param blockSize
	 *            The used block size.
	 * @return The maximum id for which a call to {@link #isSet(long)} would
	 *         return true.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private static long computeMaxSetBit(FileChannel channel, int blockSize) throws IOException {
		for (long lastBlock = (channel.size() / blockSize) - 1; lastBlock >= 0; lastBlock--) {
			ByteBuffer work = ByteBuffer.allocate(blockSize);

			final long blockMinId = lastBlock * blockSize * Byte.SIZE;

			IOUtil.readFully(channel, work, lastBlock * blockSize);
			for (int pos = work.limit() - 1; pos >= 0; pos--) {
				byte check = work.get(pos);
				if ( check != 0 ) {
					return blockMinId + pos * Byte.SIZE + highestSetBit(check);
				}
			}
		}
		return -1L;
	}

	/**
	 * Computes the index of the highest valued set bit in the given byte.
	 * 
	 * @param b
	 *            The byte to check.
	 * @return The index of the highest valued set bit in the given byte.
	 * @throws IllegalArgumentException
	 *             if the given byte equals 0.
	 */
	private static int highestSetBit(byte b) {
		for (int i = Byte.SIZE - 1; i >= 0; i--) {
			if ( (b & (byte) (1 << i)) != 0 )
				return i;
		}
		throw new IllegalArgumentException("Cannot compute highest set bit index for 0");
	}

	/**
	 * Checks block-wise, if all bits are set to 0. If so, truncates the block.
	 * 
	 * @param channel
	 *            The underlying file channel.
	 * @param blockSize
	 *            The configured block-size.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private static void truncate(FileChannel channel, int blockSize) throws IOException {
		long maxBlock = channel.size() / blockSize;
		ByteBuffer work = ByteBuffer.allocate(blockSize);
		for (long blockId = maxBlock - 1; blockId >= 0; blockId--) {
			channel.truncate((blockId + 1) * blockSize);

			IOUtil.readFully(channel, work, blockId * blockSize);
			work.flip();
			// Check byte by byte
			while (work.hasRemaining() && work.get() == 0)
				;

			// Found first block. Done!
			if ( work.hasRemaining() ) {
				break;
			}
		}
	}

	/**
	 * @return The maximum set bit index. I.e. the maximum id for which a call
	 *         to {@link #isSet(long)} would return true.
	 */
	public long getMaxSetBitOnOpen() {
		return maxSetBitOnOpen;
	}

	/**
	 * Checks if the bit for the given id is set.
	 * 
	 * @param id The id of the bit to check.
	 * @return <code>true</code> if the corresponding bit is set,
	 *         <code>false</code> otherwise.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public boolean isSet(long id) throws IOException {
		ensureOpen();
		return getRegion(id).isSet(id);
	}

	/**
	 * Sets the bit for the given id to 1.
	 * 
	 * @param id
	 *            The id of the bit to set.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public void set(long id) throws IOException {
		ensureOpen();
		getRegion(id).set(id);
	}

	/**
	 * Sets the bit for the given id to 0.
	 * 
	 * @param id
	 *            The id of the bit to unset.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public void unset(long id) throws IOException {
		ensureOpen();
		getRegion(id).unset(id);
	}

	/**
	 * Retrieves the region that holds the bit for the given id.
	 * 
	 * @param id
	 *            The requested id.
	 * @return The region that holds the bit for the given id.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private MappedRegion getRegion(long id) throws IOException {
		MappedRegion result = recent;
		if (result.isNotInMappedRange(id)) {
			try {
				result = cache.compute(id, (key, old) -> {
					if ( old == null || old.get() == null ) {
						long byteId = id / Byte.SIZE;
						long newStart = byteId / blockSize * blockSize;
						try {
							return new WeakReference<>(
								new MappedRegion(newStart, channel.map(MapMode.READ_WRITE, newStart, blockSize)));
						}
						catch (IOException ioex) {
							throw new IllegalStateException(ioex);
						}
					}
					else {
						return old;
					}
				}).get();
			}
			catch (IllegalStateException ise) {
				throw (IOException) ise.getCause();
			}
			recent = result;
		}
		return result;
	}

	/**
	 * Deletes the backing file. This operation is only permitted after
	 * {@link #close() closing} the bitmap.
	 * 
	 * @throws IOException
	 *             On any error removing the file.
	 * @throws IllegalStateException
	 *             If this operation is invoked on an open bitmap.
	 */
	public void delete() throws IOException, IllegalStateException {
		synchronized (closeLock) {
			if ( !closed )
				throw new IllegalStateException("Delete failed. Only possible if closed.");
		}
		Files.deleteIfExists(filePath);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return !closed;
	}

	/**
	 * Closes this Bitmap. Any subsequent call to methods of this instance
	 * (except {@link #delete()}) will result in an
	 * {@link IllegalStateException}
	 * 
	 * @throws IOException
	 *             On any I/O error.
	 */
	@Override
	public void close() throws IOException {
		synchronized (closeLock) {
			if ( closed )
				return;
			closed = true;
			channel.close();

			this.recent.close();
			this.recent = null;

			for (WeakReference<MappedRegion> ref : cache.values()) {
				MappedRegion r = ref.get();
				if ( r != null )
					r.close();
			}
		}

	}

	/**
	 * @throws IllegalStateException
	 *             If this bitmap is closed.
	 */
	private void ensureOpen() throws IllegalStateException {
		if ( !channel.isOpen() )
			throw new IllegalStateException("Operation not permitted on closed Bitmap.");
	}
}
