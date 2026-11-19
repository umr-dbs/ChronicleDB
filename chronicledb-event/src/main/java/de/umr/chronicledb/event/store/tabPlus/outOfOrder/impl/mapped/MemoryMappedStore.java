package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.mapped;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.UnsafeAccess;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.ElementOffsetPair;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.OutOfOrderBackend;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileChannel.MapMode;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Memory mapped backend for an {@link OutOfOrderStore}.
 * The store obeys a fixed capacity.
 * @param <T> The element type.
 */
public class MemoryMappedStore<T> implements OutOfOrderBackend<T> {
	
	private static final Logger log = LogManager.getLogger();
	
	private final Object closeLock = new Object();
	
	private final Serializer<T> serializer;
	
	private boolean closed = false;
	
	private final Path path;
	
	private final FileChannel channel;
	
	private final MappedByteBuffer buffer;

	private final AtomicInteger currentOffset;

	private final ThreadLocal<ByteBuffer> readBuffers;

	/**
	 * Creates a new instance.
	 * @param capacity The capcity of the store in bytes.
	 * @param path The path of the backing file.
	 * @param serializer The element serializer.
	 * @throws IOException On any I/O error opening the store.
	 */
	public MemoryMappedStore(int capacity, Path path, Serializer<T> serializer) throws IOException {
		this.path = path;
		this.serializer = serializer;
		
		this.channel = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
		try {
			channel.tryLock();

			// Need to get size before memory mapping, otherwise file is possibly truncated
			final long size = channel.size();

			// New File
			if (capacity < size) {
				throw new IOException(String.format("Capacity (%d bytes) is smaller than existing out-of-order file (%d) bytes.", capacity, size));
			}

			this.buffer = channel.map(MapMode.READ_WRITE, 0L, capacity);
			this.currentOffset = new AtomicInteger(0);

//			try {
//				this.buffer = channel.map(ExtendedMapMode.READ_WRITE_SYNC, 0L, capacity);
//				log.info("Out-of-order store running on NVM.");
//			} catch (IOException ioex) {
//				this.buffer = channel.map(MapMode.READ_WRITE, 0L, capacity);
//				log.info("Out-of-order store running on regular filesystem.");
//			}

			if (size == 0L) {
				log.info("Created new out-of-order file at {} with capcity of {} bytes.", path.toAbsolutePath(), capacity);
				clear();
			} else {
				long elementCount = buffer.getLong();
				currentOffset.set(buffer.getInt());
				buffer.position(currentOffset.get());
				log.info("Found existing out-of.order file at {}. File contains {} events ({} bytes).", path, elementCount, currentOffset.get());
			}
			readBuffers = ThreadLocal.withInitial(buffer::duplicate);
		} catch ( IOException e ) {
			channel.close();
			throw e;
		}

	}

	@Override
	public void clear() {
		buffer.position(0);
		buffer.putLong(0);
		buffer.putInt(Long.BYTES+Integer.BYTES);
		currentOffset.set(buffer.position());
//		buffer.force(0, Long.BYTES + Integer.BYTES);
	}

	@Override
	public int append( T element ) {
		final int oldOffset = buffer.position();
		serializer.serialize(element, buffer);
		long eventCount = buffer.getLong(0);
		buffer.putLong(0, eventCount+1);
		buffer.putInt(Long.BYTES, buffer.position());
		currentOffset.set(buffer.position());
		// Force flush
//		buffer.force(oldOffset, buffer.position()-oldOffset);
//		buffer.force(0, Long.BYTES + Integer.BYTES);
		return oldOffset;
	}

	@Override
	public T getFromOffset(int offset ){
		if(offset >= currentOffset.get()){
			throw new IndexOutOfBoundsException();
		}
		return serializer.deserialize(readBuffers.get().position(offset));
	}

	@Override
	public boolean isEmpty() {
		return buffer.getLong(0) == 0;
	}

	@Override
	public Iterator<ElementOffsetPair<T>> iterateWithOffsets() {
		return new Iterator<>() {
			final ByteBuffer clone = readBuffers.get().duplicate().position(Long.BYTES + Integer.BYTES).limit(currentOffset.get());

			@Override
			public boolean hasNext() {
				return clone.hasRemaining();
			}

			@Override
			public ElementOffsetPair<T> next() {
				int offset = clone.position();
				return new ElementOffsetPair<>(serializer.deserialize(clone), offset);
			}
		};
	}

	@Override
	public void close() throws IOException {
		synchronized (closeLock) {
			if ( closed )
				return;
			log.info("Closing out-of-order file at {}.", path);
			closed = true;
			this.channel.close();
			UnsafeAccess.UNSAFE.invokeCleaner(buffer);
		}
	}

	@Override
	public boolean isOpen() {
		return !closed;
	}
}
