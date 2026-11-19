package de.umr.chronicledb.io.buffer.impl.base;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.EvictionStrategy;
import de.umr.chronicledb.io.buffer.impl.base.AbstractBufferEntry.EntryDeletedException;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.util.BulkOperationIOException;
import de.umr.chronicledb.io.util.BulkOperationRuntimeException;

/**
 * Base for various buffer implementations. The store is backed by a
 * {@link Map} and all access is delegated to
 * {@link Map#compute(Object, BiFunction)}. This way, {@link ConcurrentBuffer}
 * implementations can guarantee atomicity of access.
 * 
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public abstract class AbstractMapBuffer<Key, Value> implements Buffer<Key, Value> {

	private static final Logger																							log			= LogManager
			.getLogger();

	private final Object																								closeLock	= new Object();
	private volatile boolean																							closed		= false;

	private final int																									maxSize;

	private final BufferBackend<Key, Value>																				backend;

	private final Map<Key, Optional<AbstractBufferEntry<Key, Value>>>													store;

	private final EvictionStrategy<Key>																					evictionStrategy;

	/** The compute function for get-like operations */
	private final BiFunction<Key, Optional<AbstractBufferEntry<Key, Value>>, Optional<AbstractBufferEntry<Key, Value>>>	getFunc;

	/** The compute function for evict operations */
	private final BiFunction<Key, Optional<AbstractBufferEntry<Key, Value>>, Optional<AbstractBufferEntry<Key, Value>>>	evictFunc;

	/** The compute function for flush operations */
	private final BiFunction<Key, Optional<AbstractBufferEntry<Key, Value>>, Optional<AbstractBufferEntry<Key, Value>>>	flushFunc;

	/** The compute function for closing the buffer */
	private final BiConsumer<Key, Optional<AbstractBufferEntry<Key, Value>>>											closeFunc;

	/**
	 * Creates a new ConcurrentMapBuffer instance from the given spec.
	 * 
	 * @param maxSize
	 *            The maximum size of this buffer (in elements).
	 * @param backend
	 *            The backend to synchronize with.
	 * @param strategy
	 *            The eviction strategy to apply.
	 */
	public AbstractMapBuffer(Map<Key, Optional<AbstractBufferEntry<Key, Value>>> store, int maxSize,
			BufferBackend<Key, Value> backend, EvictionStrategy<Key> strategy) {
		this.maxSize = maxSize;
		this.backend = backend;
		this.store = store;
		this.evictionStrategy = strategy;

		this.getFunc = (key, old) -> {

			Optional<AbstractBufferEntry<Key, Value>> result = old;
			try {
				// Fresh fetch
				if ( old == null ) {
					Optional<Value> val = backend.fetch(key);
					evictionStrategy.added(key);
					evictionStrategy.accessed(key);
					result = val.map(v -> createEntry(key, v, false, false));
				}
				// Buffered value present
				else {
					evictionStrategy.accessed(key);
				}
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}

			// Temporarily increase ref count to avoid eviction
			// until the actual result (e.g. via getReference()) is computed
			result.ifPresent(AbstractBufferEntry::increaseRefCount);
			return result;
		};

		this.evictFunc = (key, old) -> {
			try {

				// Cannot be removed due to existing references
				if ( old.isPresent() && old.get().getRefCount() > 0 ) {
					return old;
				}
				// Remove is OK, flush to disk
				else if ( old.isPresent() ) {
					old.get().propagateToBackend(backend, true);
					return null;
				}
				// Remove is OK for empty cache entries
				else {
					return null;
				}
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}
		};

		this.flushFunc = (key, old) -> {
			try {
				if ( old == null ) {
					return null;
				}
				if ( old.isPresent() ) {
					old.get().propagateToBackend(backend, false);
				}
				return old.isPresent() && !old.get().isDeleted() ? old : Optional.empty();
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}
		};

		this.closeFunc = (key, value) -> {
			RuntimeException error = null;
			if (value.isPresent()) {
				// Check if entry is referenced.
				if (value.get().getRefCount() > 0) {
					error = new IllegalStateException(
							String.format("Error while closing Buffer. Entry %s still referenced.", key));
				}
				// In any case, try to propagate to backend.
				try {
					value.get().propagateToBackend(backend, true);
				} catch (IOException ex) {
					if (error != null)
						ex.addSuppressed(error);
					error = new WrappingIOException(ex);
				} catch (RuntimeException re) {
					if (error != null)
						re.addSuppressed(error);
					error = re;
				}
			}
			if (error != null)
				throw error;
		};
	}

	protected abstract AbstractBufferEntry<Key, Value> createEntry(Key key, Value value, boolean dirty, boolean isTransient);

	protected abstract boolean enterEvict(Key key);

	protected abstract void exitEvict(Key key);

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Managed<Key, Value>> get(Key key) throws IllegalStateException, IOException {
		ensureState();
		return createReference(key, AbstractBufferEntry::getReference);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<ReadOnly<Key, Value>> getReadOnlyInstance(Key key) throws IllegalStateException, IOException {
		ensureState();
		return createReference(key, AbstractBufferEntry::getReadOnlyReference);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Writable<Key, Value>> getWritableInstance(Key key) throws IllegalStateException, IOException {
		ensureState();
		return createReference(key, AbstractBufferEntry::getWritableReference);
	}

	/**
	 * Internal helper to manage reference creation and the corresponding
	 * reference count.
	 * 
	 * @param key The key of the entry.
	 * @param map The function to apply
	 * @return The mapped buffer entry.
	 * @throws IllegalStateException If the value is retrieved from the backend, but the backend is closed.
	 * @throws IOException On any I/O error fetching the value from the backend.
	 */
	private <T> Optional<T> createReference(Key key, Function<AbstractBufferEntry<Key, Value>, T> map)
			throws IllegalStateException, IOException {
		try {
			Optional<AbstractBufferEntry<Key, Value>> check = store.compute(key, getFunc);
			try {
				cleanUp();
				return check.map(map);
			}
			// Marked deleted
			catch (EntryDeletedException ede) {
				return Optional.empty();
			}
			// Release temporary ref count
			finally {
				check.ifPresent(AbstractBufferEntry::decreaseRefCount);
			}
		}
		catch (WrappingIOException bce) {
			throw bce.getCause();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Managed<Key, Value> attach(Key key, Value value, boolean flush) throws IllegalStateException, IOException {
		ensureState();
		// Cannot be empty!
		try {
			AbstractBufferEntry<Key, Value> check = store.compute(key, new AttachFunction(value, flush)).orElseThrow();
			try {
				cleanUp();
				return check.getReference();
			}
			finally {
				check.decreaseRefCount();
			}
		}
		catch (WrappingIOException bce) {
			throw bce.getCause();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void flush(Key key) throws IllegalStateException, IOException {
		ensureState();
		try {
			store.compute(key, flushFunc);
		}
		catch (WrappingIOException bce) {
			throw bce.getCause();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void flush() throws IllegalStateException, BulkOperationIOException {
		ensureState();
		// Collect all encountered exceptions.
		List<Exception> errors = new ArrayList<>();
		store.forEach((key, value) -> {
			try {
				flushFunc.apply(key, value);
			}
			catch (Exception e) {
				errors.add(e);
			}
		});
		packAndThrowBatchExceptions("Flush", errors);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getCapacity() throws IllegalStateException {
		ensureState();
		return maxSize;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getUsedCapacity() throws IllegalStateException {
		ensureState();
		return evictionStrategy.getKeyCount();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getRemainingCapacity() throws IllegalStateException {
		ensureState();
		return maxSize - evictionStrategy.getKeyCount();
	}

	/**
	 * Cleans up at most one entry from the cache, if the size is exceeded
	 */
	private void cleanUp() {
		if ( evictionStrategy.getKeyCount() > maxSize ) {
			Iterator<Key> victimIterator = evictionStrategy.iteratePotentialVictims();
			while (victimIterator.hasNext()) {
				Key k = victimIterator.next();
				// Skip keys that are processed by another thread.
				if ( !enterEvict(k) )
					continue;
				try {
					// Done if this returns null
					if ( store.computeIfPresent(k, evictFunc) == null ) {
						victimIterator.remove();
						return;
					}
				}
				finally {
					// Release key
					exitEvict(k);
				}

			}
			// If we reach this point, no entry could be evicted
			log.warn("Buffer cleanup failed. All entries are fixed.", new IllegalStateException());
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final void close() throws IllegalStateException, BulkOperationIOException {
		synchronized (closeLock) {
			List<Exception> errors = new ArrayList<>();
			if ( closed )
				return;
			closed = true;
			// Check reference count and flush to backend
			store.forEach((key, value) -> {
				try {
					closeFunc.accept(key, value);
				}
				catch (Exception e) {
					errors.add(e);
				}
			});
			store.clear();
			packAndThrowBatchExceptions("Close", errors);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean isOpen() {
		return !closed;
	}

	/**
	 * Ensures that this instance was properly opened.
	 * 
	 * @throws IllegalStateException
	 *             If the conditions are not satisfied.
	 */
	private void ensureState() {
		if ( closed )
			throw new IllegalStateException("Operation not permitted on close Buffer.");
	}

	/**
	 * Packs the given list of exceptions into a
	 * {@link BulkOperationIOException} or a
	 * {@link BulkOperationRuntimeException}. The runtime version is thrown, if
	 * all given exceptions are runtime exceptions.
	 * 
	 * @param caller
	 *            The name of the calling method.
	 * @param errors
	 *            The list of exceptions.
	 */
	private void packAndThrowBatchExceptions(String caller, List<Exception> errors) throws BulkOperationIOException {
		if ( errors.isEmpty() ) {
			return;
		}

		final List<Exception> unwrapped = errors.stream()
				.map(e -> (e instanceof WrappingIOException) ? ((WrappingIOException) e).getCause() : e)
				.collect(Collectors.toList());

		final String message = String.format(
				"%s failed. An error occurred for at least one element of a bulk operation. See suppressed exceptions for details.",
				caller);

		if ( unwrapped.stream().allMatch(x -> x instanceof RuntimeException) ) {
			throw new BulkOperationRuntimeException(message,
					unwrapped.stream().map(x -> (RuntimeException) x).collect(Collectors.toList()));
		}
		else {
			throw new BulkOperationIOException(message, unwrapped);
		}
	}

	///////////////////////////////////////////// Helper classes ////////////////////////////////

	/**
	 * Manages attaching new Entries to the buffer
	 */
	private class AttachFunction implements
			BiFunction<Key, Optional<AbstractBufferEntry<Key, Value>>, Optional<AbstractBufferEntry<Key, Value>>> {

		/** The new value to attach */
		private final Value		value;

		/**
		 * Indicator whether to immediately flush the new entry to the backend
		 */
		private final boolean	flush;

		/**
		 * Creates a new AttachFunction instance.
		 * 
		 * @param value
		 *            The new value to attach.
		 * @param flush
		 *            <code>true</code> if the new entry should immediately be
		 *            flushed to the backend, <code>false</code> otherwise.
		 */
		private AttachFunction(Value value, boolean flush) {
			this.value = value;
			this.flush = flush;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Optional<AbstractBufferEntry<Key, Value>> apply(Key key, Optional<AbstractBufferEntry<Key, Value>> old) {
			try {
				prepareAttach(key, old);
				if ( flush )
					backend.update(key, value);
				if ( old == null )
					evictionStrategy.added(key);

				AbstractBufferEntry<Key, Value> entry = createEntry(key, value, !flush, !flush);
				entry.increaseRefCount();
				return Optional.of(entry);
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}
		}

		/**
		 * Checks various error conditions and throws corresponding exceptions.
		 * 
		 * @param key
		 *            The key of the elements to attach.
		 * @param old
		 *            The old value buffered for key.
		 * @throws IOException
		 *             On any IO error occurring in the backend.
		 */
		private void prepareAttach(Key key, Optional<AbstractBufferEntry<Key, Value>> old) throws IOException {
			// Not in cache, check if updateable
			if ( old == null ) {
				// Already exists
				if ( backend.contains(key) ) {
					throw new IllegalStateException(String.format("Key already exists: %s.", key));
				}
				// Update for key not permitted
				else if ( !backend.isUpdateable(key) ) {
					throw new IllegalStateException(String.format("Invalid Key: %s.", key));
				}

			}
			// There is a cached value
			else if ( old.isPresent() ) {
				AbstractBufferEntry<Key, Value> entry = old.get();
				// Flush pending deletion to reflect the behaviour of the backend when attaching
				if ( entry.isDeleted() ) {
					entry.propagateToBackend(backend, true);
					if ( !backend.isUpdateable(key) ) {
						throw new IllegalStateException(String.format("Invalid Key: %s.", key));
					}
				}
				// Entry is alive
				else {
					throw new IllegalStateException(String.format("Key already exists: %s.", key));
				}
			}
		}

	}
}
