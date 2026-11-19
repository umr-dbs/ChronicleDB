package de.umr.chronicledb.io.buffer.impl;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.EvictionStrategy;
import de.umr.chronicledb.io.buffer.impl.base.AbstractBufferEntry;
import de.umr.chronicledb.io.buffer.impl.base.AbstractMapBuffer;

import java.util.HashMap;

/**
 * A {@link Buffer} implementation backed by a {@link HashMap}. This
 * implementation makes no guarantees for concurrent access.
 * 
 * @param <Key>
 *            The key type, used to access managed elements
 * @param <Value>
 *            The type of the managed elements
 */
public final class MapBuffer<Key, Value> extends AbstractMapBuffer<Key, Value> {

	/**
	 * Creates a new instance based on the given spec.
	 * 
	 * @param maxSize
	 *            The maximum size of this buffer (in elements).
	 * @param backend
	 *            The backend to synchronize with.
	 * @param strategy
	 *            The eviction strategy to apply.
	 */
	public MapBuffer(int maxSize, BufferBackend<Key, Value> backend, EvictionStrategy<Key> strategy) {
		super(new HashMap<>(), maxSize, backend, strategy);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected boolean enterEvict(Key key) {
		return true;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected void exitEvict(Key key) {
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected MapBufferEntry createEntry(Key key, Value value, boolean dirty, boolean isTransient ) {
		return new MapBufferEntry(key, value, dirty, isTransient);
	}

	/**
	 * A basic implementation of {@link AbstractBufferEntry}. This
	 * implementation makes no guarantees regarding thread safety.
	 */
	private final class MapBufferEntry extends AbstractBufferEntry<Key, Value> {

		/**
		 * Creates a new instance
		 * 
		 * @param key
		 *            The key of the given value
		 * @param value
		 *            The value to manage
		 * @param dirty
		 *            <code>true</code> if the value is not in sync with the
		 *            backend at the time of construction, <code>false</code>
		 *            otherwise.
		 * @param isTransient
		 * 	 		  Indicator this entry exists in the backend (<code>false</code>) or not (<code>true</code>).
		 */
		MapBufferEntry(Key key, Value value, boolean dirty, boolean isTransient) {
			super(key, value, dirty, isTransient);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Managed<Key, Value> getReference() throws EntryDeletedException {
			if ( isDeleted() )
				throw new EntryDeletedException(
					String.format("Cannot obtain Managed for deleted entry. Key: %s.", getKey()));
			return new ManagedImpl();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public ReadOnly<Key, Value> getReadOnlyReference() throws EntryDeletedException {
			if ( isDeleted() )
				throw new EntryDeletedException(
					String.format("Cannot obtain ReadOnly for deleted entry. Key: %s.", getKey()));
			else
				return new ReadOnlyImpl();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Writable<Key, Value> getWritableReference() throws EntryDeletedException {
			if ( isDeleted() )
				throw new EntryDeletedException(
					String.format("Cannot obtain Writable for deleted entry. Key: %s.", getKey()));
			else
				return new WritableImpl();
		}

		/**
		 * Implementation of the {@link Managed} interface.
		 */
		private final class ManagedImpl extends AbstractManagedImpl {

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				// Nothing to do
			}

		}

		/**
		 * Implementation of the {@link ReadOnly} interface.
		 */
		private final class ReadOnlyImpl extends AbstractReadOnlyImpl {

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				// Nothing to do
			}
		}

		/**
		 * Implementation of the {@link Writable} interface.
		 */
		private final class WritableImpl extends AbstractWritableImpl {

			/**
			 * {@inheritDoc}
			 */
			@Override
			protected void onClose() {
				// Nothing to do
			}
		}
	}
}
