package de.umr.chronicledb.io.buffer;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import de.umr.chronicledb.io.util.BulkOperationIOException;
import de.umr.chronicledb.io.util.SafeCloseable;

/**
 * A buffer holds a defined amount of elements in main memory. It ensures, hat
 * there is exactly one in-memory representation of a managed object. The buffer
 * offers three methods for accessing the underlying data:
 * <ol>
 * <li>{@link #get(Object)}: Returns a {@link Managed} instance. This is best
 * suited if executing multiple short lived actions (both read/write), and the
 * underlying data is allowed to change in between those actions.</li>
 * 
 * <li>{@link #getReadOnlyInstance(Object)}: Returns a {@link ReadOnly}
 * instance. This is suitable for long running read-only actions. It is
 * guaranteed that the underlying data does not change during the lifetime of
 * the returned {@link ReadOnly}.</li>
 * </ol>
 * 
 * Please note, that each instance obtained via one those three methods must be
 * explicitly released by calling the corresponding close method. Otherwise, it
 * is not synchronized with the storage and the system may run out of memory if
 * too many objects are loaded.
 * 
 * A buffer is always connected to a {@link BufferBackend} which synchronizes
 * the content with the backing storage.
 *
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public interface Buffer<Key, Value> extends SafeCloseable {

	/**
	 * Function that manipulates a {@link Buffer} entry.
	 * @param <Value> The value type of the buffer.
	 */
	@FunctionalInterface
	interface ModifcationFunction<Value> {
		/**
		 * Potetially modifies the given value and signals
		 * the changes that were made (if any).
		 * @param v The value to update
		 * @return Indicator which changes were made.
		 * @throws IOException
		 * 	On any I/O related error while modifying th value.
		 */
		ModResult<Value> apply(Value v) throws IOException;
	}


	/**
	 * Retrieves a managed instance of the value represented by given key. If
	 * the value is present in the buffer, it is returned. Otherwise it is
	 * fetched from the {@link BufferBackend backend}, added to the buffer and
	 * then returned.
	 * 
	 * @param key
	 *            The key of the value to retrieve.
	 * @return The managed instance of the value for the given key.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws IOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	Optional<Managed<Key, Value>> get(Key key) throws IllegalStateException, IOException;

	/**
	 * Retrieves a read-only instance of the value represented by given key. If
	 * the value is present in the buffer, it is returned. Otherwise it is
	 * fetched from the {@link BufferBackend backend}, added to the buffer and
	 * then returned.
	 * 
	 * @param key
	 *            The key of the value to retrieve.
	 * @return The read-only instance
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws IOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	Optional<ReadOnly<Key, Value>> getReadOnlyInstance(Key key) throws IllegalStateException, IOException;

	/**
	 * Retrieves a writable instance of the value represented by given key. If
	 * the value is present in the buffer, it is returned. Otherwise it is
	 * fetched from the {@link BufferBackend backend}, added to the buffer and
	 * then returned.
	 * 
	 * @param key
	 *            The key of the value to retrieve.
	 * @return The writable instance
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws IOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	Optional<Writable<Key, Value>> getWritableInstance(Key key) throws IllegalStateException, IOException;

	/**
	 * Attaches the value to the StorageManager and thus save it on the
	 * underlying persistent storage. After a value is attached, access to this
	 * value MUST be done via the returned managed instance.
	 * 
	 * @param value
	 *            The value to attach.
	 * @param flush
	 *            indicator whether to immediately persist the newly attached
	 *            entry
	 * @return The managed instance of the given value.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws IOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	Managed<Key, Value> attach(Key key, Value value, boolean flush) throws IllegalStateException, IOException;

	/**
	 * Flushes the entry for the given key to persistent storage, if it was
	 * modified.
	 * 
	 * @param key
	 *            The key of the entry to flush.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws IOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	void flush(Key key) throws IllegalStateException, IOException;

	/**
	 * Flushes all modified entries.
	 * 
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer or the
	 *             corresponding {@link BufferBackend} is already closed.
	 * @throws BulkOperationIOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	void flush() throws IllegalStateException, BulkOperationIOException;

	/**
	 * @return The total capacity of the buffer.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer.
	 */
	int getCapacity() throws IllegalStateException;

	/**
	 * @return The used capacity of the buffer.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer.
	 */
	int getUsedCapacity() throws IllegalStateException;

	/**
	 * @return The remaining capacity of the buffer.
	 * @throws IllegalStateException
	 *             If this operation is called on a closed buffer.
	 */
	int getRemainingCapacity() throws IllegalStateException;

	/**
	 * Closes the Buffer. After a close operation, any call further method call
	 * on this instance will fail. Repeated calls to close have no effect.
	 * 
	 * @throws IllegalStateException
	 *             If any entry is still referenced while invoking this
	 *             operation, or the corresponding {@link BufferBackend} is
	 *             already closed.
	 * @throws BulkOperationIOException
	 *             On any error synchronizing the buffer with the corresponding
	 *             {@link BufferBackend}.
	 */
	void close() throws IllegalStateException, BulkOperationIOException;

	///////////////////////////////// Inner interfaces //////////////////////////////////

	/**
	 * Result describing the change made to a buffered value.
	 * 
	 * @param <T>
	 *            The Value Type
	 */
	class ModResult<T> {

		/** The change type */
		public enum ChangeType {
			UNMODIFIED, MODIFIED, REPLACED, DELETED
		}

		private final ChangeType	changeType;

		private final T			value;

		private ModResult(ChangeType changeType, T value) {
			this.changeType = changeType;
			this.value = value;
		}

		/**
		 * @return the changeType
		 */
		public ChangeType getChangeType() {
			return changeType;
		}

		/**
		 * @return the value
		 */
		public T getValue() {
			return value;
		}

		/**
		 * @return A result of type unmodified.
		 */
		public static <T> ModResult<T> unmodified() {
			return new ModResult<>(ChangeType.UNMODIFIED, null);
		}

		/**
		 * @return A result of type modified.
		 */
		public static <T> ModResult<T> modified() {
			return new ModResult<>(ChangeType.MODIFIED, null);
		}

		/**
		 * @param newValue
		 *            The new value
		 * @return A result of type replace
		 */
		public static <T> ModResult<T> replaced(T newValue) {
			return new ModResult<>(ChangeType.REPLACED, newValue);
		}

		/**
		 * @return A result of type deleted.
		 */
		public static <T> ModResult<T> deleted() {
			return new ModResult<>(ChangeType.DELETED, null);
		}
	}

	/**
	 * A reference to a value managed by a {@link Buffer}. Methods for reading
	 * and modifying the buffered value are provided via the
	 * {@link #readOnly(Consumer)}, {@link #modify(ModifcationFunction)} methods. This
	 * instance MUST be explicitly closed (see {@link #close()}) after use in
	 * order to prevent resource leaks. After a call to {@link #close()}, all
	 * further actions on this instance will result in an
	 * {@link IllegalStateException}.
	 * 
	 * @param <Key>
	 *            The key type, used to access the entries
	 * @param <Value>
	 *            The value type managed by underlying buffer
	 */
	interface Managed<Key, Value> extends SafeCloseable {

		/**
		 * @return The key of the managed entry.
		 */
		Key getKey();

		/**
		 * Executes the given action on the underlying value. Depending of the
		 * return value of the given function - marks the value as modified or
		 * deleted. This way the {@link Buffer} can propagate the changes to the
		 * underlying {@link BufferBackend}.
		 * 
		 * @param action
		 *            The action to execute.
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 */
		void modify(ModifcationFunction<Value> action) throws IllegalStateException, IOException;

		/**
		 * Executes the given action on the underlying value. This method should
		 * be used when the underlying value is accessed in a read-only fashion.
		 * 
		 * @param action
		 *            The read-only action to execute
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 */
		default void readOnly(Consumer<Value> action) throws IllegalStateException {
			get((Function<Value, Void>) t -> {
				action.accept(t);
				return null;
			});
		}

		/**
		 * Executes the given action on the underlying value. This method should
		 * be used when the underlying value is accessed in a read-only fashion.
		 * 
		 * @param action
		 *            The action to execute
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 */
		<T> T get(Function<Value, T> action) throws IllegalStateException;

		/**
		 * This operation works similar to {@link #modify(ModifcationFunction)}, but
		 * instead of modifying the value, it is completely replaced.
		 * 
		 * @param value
		 *            The replacement value.
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 * @throws IOException
		 * 			   If the replacement could not be synced with the underlying storage
		 */
		default void replace(final Value value) throws IllegalStateException, IOException {
			modify(x -> ModResult.replaced(value));
		}

		/**
		 * Tells if the underlying value is scheduled for deletion. If this is
		 * the case, all operations will fail with an
		 * {@link IllegalStateException}.
		 * 
		 * @return <code>true</code>, if the underlying value is scheduled for
		 *         execution, <code>false</code> otherwise.
		 */
		boolean isDeleted();

		/**
		 * Schedules the underlying value for deletion.
		 * 
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was already scheduled for deletion.
		 * @throws IOException
		 * 				If the deletion could not be synced with the underlying storage
		 */
		default void delete() throws IllegalStateException, IOException {
			modify(x -> ModResult.deleted());
		}

		/**
		 * Tells, that this value is no longer used and it is save, to evict it
		 * from main memory. After closing, all subsequent operations on this
		 * Managed instance will fail with an {@link IllegalStateException}. It
		 * is safe to call this method multiple times.
		 */
		void close();
	}

	/**
	 * Represents a read-only view to a value managed by a {@link Buffer}.
	 */
	interface ReadOnly<Key, Value> extends SafeCloseable {

		/**
		 * @return The key of the managed value.
		 */
		Key getKey();

		/**
		 * Returns the underlying value. This value MUST NOT be mutated when
		 * obtained via this method.
		 * 
		 * @return The value managed by this instance
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing}.
		 */
		Value getValue() throws IllegalStateException;

		/**
		 * Tells, that this value is no longer used and it is save, to evict it
		 * from main memory. After closing, all subsequent operations on this
		 * instance will fail with an {@link IllegalStateException}. It is safe
		 * to call this method multiple times.
		 */
		void close();
	}

	/**
	 * Represents a read/write view to a value managed by a {@link Buffer}.
	 */
	interface Writable<Key, Value> extends SafeCloseable {

		/**
		 * @return The key of the managed value.
		 */
		Key getKey();

		/**
		 * Executes the given action on the underlying value. Depending of the
		 * return value of the given function - marks the value as modified or
		 * deleted. This way the {@link Buffer} can propagate the changes to the
		 * underlying {@link BufferBackend}.
		 * 
		 * @param action
		 *            The action to execute.
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 * @throws IOException
		 *             If the result cannot be synced with the storage backend, or
		 *             the modification function throws an IO Exception.
		 */
		void modify(ModifcationFunction<Value> action) throws IllegalStateException, IOException;

		/**
		 * Executes the given action on the underlying value. This method should
		 * be used when the underlying value is accessed in a read-only fashion.
		 * 
		 * @param action
		 *            The action to execute
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 */
		<T> T get(Function<Value, T> action) throws IllegalStateException;

		/**
		 * This operation works similar to {@link #modify(ModifcationFunction)}, but
		 * instead of modifying the value, it is completely replaced.
		 * 
		 * @param value
		 *            The replacement value.
		 * @throws IllegalStateException
		 *             If this method is invoked after {@link #close() closing},
		 *             or after the value was scheduled for deletion.
		 * @throws IOException
		 * 			   If the replacement could not be synced with the underlying storage
		 */
		default void replace(final Value value) throws IllegalStateException, IOException {
			modify(x -> ModResult.replaced(value));
		}

		/**
		 * Schedules the underlying value for deletion.
		 * 
		 * @throws IllegalStateException
		 * 			   If this method is invoked after {@link #close() closing},
		 * 		       or after the value was already scheduled for deletion.
		 * @throws IOException
 		 * 			   If the deletion could not be synced with the underlying storage
		 */
		default void delete() throws IllegalStateException, IOException {
			modify(x -> ModResult.deleted());
		}

		/**
		 * Tells if the underlying value is scheduled for deletion. If this is
		 * the case, all operations will fail with an
		 * {@link IllegalStateException}.
		 * 
		 * @return <code>true</code>, if the underlying value is scheduled for
		 *         execution, <code>false</code> otherwise.
		 */
		boolean isDeleted();

		/**
		 * Tells, that this value is no longer used and it is save, to evict it
		 * from main memory. After closing, all subsequent operations on this
		 * instance will fail with an {@link IllegalStateException}. It is safe
		 * to call this method multiple times.
		 */
		void close();
	}

}
