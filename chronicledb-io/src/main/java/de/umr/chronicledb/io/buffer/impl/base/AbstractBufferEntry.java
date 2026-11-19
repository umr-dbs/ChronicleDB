package de.umr.chronicledb.io.buffer.impl.base;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.util.SafeCloseable;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * A managed entry encapsulates a key value pair managed by a
 * {@link de.umr.chronicledb.io.buffer.Buffer}. It provides all methods to safely read and modify the
 * underlying value and counts references to it. To work with the underlying
 * object, a {@link Managed} instance can be obtained via
 * {@link #getReference()}.
 *
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public abstract class AbstractBufferEntry<Key, Value> {

	/** The reference counter for this entry */
	private final AtomicInteger	refCount	= new AtomicInteger(0);

	/** The key of the managed value */
	private final Key			key;

	/** Tha managed value */
	private Value				value;

	/** Flag indicating if the underlying value was modified or not */
	private boolean				dirty;

	/** Flag indicating if the underlying value is scheduled for deletion */
	private boolean				deleted;

	/** Indicator whether a delete was propagated to the backing storage */
	private boolean				deletePropagated;

	/** Flag indicating that this entry was attached, but not yet flushed to the backend */
	private boolean isTransient;

	/**
	 * Creates a new instance
	 * 
	 * @param key
	 *            The key of the given value
	 * @param value
	 *            The value to manage
	 * @param dirty
	 *            <code>true</code> if the value is not in sync with the backend
	 *            at the time of construction, <code>false</code> otherwise.
	 * @param isTransient
	 * 			  Indicator this entry exists in the backend (<code>false</code>) or not (<code>true</code>).
	 */
	protected AbstractBufferEntry(Key key, Value value, boolean dirty, boolean isTransient) {
		this.key = key;
		this.value = value;
		this.dirty = dirty;
		this.deleted = false;
		this.isTransient = isTransient;
	}

	/**
	 * Propagates the changes to the backend, if any.
	 * 
	 * @param backend
	 *            The backend
	 * @param failFast
	 *            Indicates that the operation should fail immediately (e.g.,
	 *            not try to acquire locks).
	 * @throws IllegalStateException
	 *             On state errors reported by the backend or when failing fast.
	 * @throws IOException
	 *             On I/O errors reported by the backend.
	 */
	public void propagateToBackend(BufferBackend<Key, Value> backend, boolean failFast)
		throws IllegalStateException, IOException {
		if ( deleted && !isTransient && !deletePropagated ) {
			backend.delete(key);
			deletePropagated = true;
		}
		else if ( dirty ) {
			backend.update(key, value);
			isTransient = dirty = false;
		}
	}

	/**
	 * Executes the given action on the underlying value with an exclusive lock.
	 * That is, modifications are allowed. The given action should return
	 * <code>true</code> if the value was modified and <code>false</code>
	 * otherwise.
	 * 
	 * @param action
	 *            The action to execute
	 */
	protected void applyModification(Buffer.ModifcationFunction<Value> action) throws EntryDeletedException, IOException {
		if ( deleted )
			throw new EntryDeletedException(String.format("Entry %s was deleted.", key));
		var res = action.apply(value);
		switch (res.getChangeType()) {
			case DELETED:
				deleted = true;
				break;
			case REPLACED:
				value = res.getValue();
			case MODIFIED:
				dirty = true;
				break;
			case UNMODIFIED:
				break;
		}
	}

	/**
	 * Executes the given action on the underlying value with a shared lock.
	 * That is, this method should be used for read-only operations.
	 * 
	 * @param action
	 *            The action to execute
	 */
	protected <T> T applyRead(Function<Value, T> action) throws EntryDeletedException {
		if ( deleted )
			throw new IllegalStateException(String.format("Entry %s was deleted.", key));
		return action.apply(value);
	}

	/**
	 * @return A managed instance of this entry
	 */
	public abstract Managed<Key, Value> getReference() throws EntryDeletedException;

	/**
	 * @return A read-locked instance of this entry
	 * @throws IllegalStateException
	 *             If the underlying value was deleted.
	 */
	public abstract ReadOnly<Key, Value> getReadOnlyReference() throws EntryDeletedException;

	/**
	 * @return A writable instance of this entry
	 * @throws IllegalStateException
	 *             If the underlying value was deleted.
	 */
	public abstract Writable<Key, Value> getWritableReference() throws EntryDeletedException;

	/**
	 * @return The current reference count for this entry
	 */
	public final int getRefCount() {
		return this.refCount.get();
	}

	/**
	 * Increases the reference count for this entry.
	 */
	public final void increaseRefCount() {
		this.refCount.incrementAndGet();
	}

	/**
	 * Decreases the reference count for this entry.
	 */
	public final void decreaseRefCount() {
		this.refCount.decrementAndGet();
	}

	/**
	 * @return <code>true</code> if this entry was scheduled for deletion,
	 *         <code>false</code>
	 */
	public final boolean isDeleted() {
		return this.deleted;
	}

	/**
	 * @return the key
	 */
	public final Key getKey() {
		return this.key;
	}

	/**
	 * @return the value
	 */
	public final Value getValue() {
		return this.value;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return "ManagedEntry [key=" + key + ", value=" + value + ", refCount=" + refCount + ", dirty=" + dirty +
			", deleted=" + deleted + "]";
	}

	/* ****************************************************************************************
	 * 
	 * INNER CLASSES
	 * 
	 * ****************************************************************************************/

	/**
	 * Indicated access to a deleted entry.
	 */
	public static class EntryDeletedException extends IllegalStateException {

		/** The serialVersionUID */
		private static final long serialVersionUID = 1L;

		/**
		 * Creates a new EntryDeletedException instance
		 * 
		 * @param message A description of the error.
		 */
		public EntryDeletedException(String message) {
			super(message);
		}
	}

	private abstract class AbstractCloseableReference implements SafeCloseable {

		private final Object		closeLock	= new Object();

		private volatile boolean	closed		= false;

		protected AbstractCloseableReference() {
			AbstractBufferEntry.this.increaseRefCount();
		}

		/**
		 * @return The key of the underlying entry
		 */
		public final Key getKey() {
			return AbstractBufferEntry.this.getKey();
		}

		/**
		 * @return <code>true</code>, if the underlying value is scheduled for
		 *         execution, <code>false</code> otherwise.
		 */
		public final boolean isDeleted() {
			ensureOpen();
			return AbstractBufferEntry.this.isDeleted();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final void close() {
			synchronized (closeLock) {
				if ( closed )
					return;
				closed = true;
				try {
					onClose();
				}
				finally {
					AbstractBufferEntry.this.decreaseRefCount();
				}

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
		 * Trigger called if this ReadOnly is closed. It is guaranteed that is
		 * method is called at most once per instance.
		 */
		protected abstract void onClose();

		/**
		 * Ensures that this entry is neither closed nor scheduled for deletion.
		 * 
		 * @throws IllegalStateException
		 *             If the conditions are not satisfied.
		 */
		protected final void ensureOpen() throws IllegalStateException {
			if ( closed )
				throw new IllegalStateException("Operation not permitted on released/deleted element.");
		}

	}

	/**
	 * Implementation of the managed interface.
	 */
	protected abstract class AbstractManagedImpl extends AbstractCloseableReference implements Managed<Key, Value> {

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final void modify(Buffer.ModifcationFunction<Value> action) throws IllegalStateException, IOException {
			ensureOpen();
			applyModification(action);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final <T> T get(Function<Value, T> action) throws IllegalStateException {
			ensureOpen();
			return applyRead(action);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public String toString() {
			return "Managed [" + AbstractBufferEntry.this + "]";
		}
	}

	/**
	 * Implementation of the {@link ReadOnly} interface.
	 */
	protected abstract class AbstractReadOnlyImpl extends AbstractCloseableReference implements ReadOnly<Key, Value> {

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Value getValue() {
			ensureOpen();
			return AbstractBufferEntry.this.getValue();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public String toString() {
			return "ReadOnly [" + AbstractBufferEntry.this + "]";
		}
	}

	/**
	 * Implementation of the {@link Writable} interface.
	 */
	protected abstract class AbstractWritableImpl extends AbstractCloseableReference implements Writable<Key, Value> {

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void modify(Buffer.ModifcationFunction<Value> action) throws IllegalStateException, IOException {
			ensureOpen();
			AbstractBufferEntry.this.applyModification(action);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public <T> T get(Function<Value, T> action) throws IllegalStateException {
			ensureOpen();
			return AbstractBufferEntry.this.applyRead(action);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public String toString() {
			return "Writable [" + AbstractBufferEntry.this + "]";
		}
	}

}
