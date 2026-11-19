package de.umr.chronicledb.common.query.cursor.impl;

import java.io.IOException;
import java.util.Optional;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.util.WrappingIOException;

/**
 * Abstract implementation of the {@link Cursor} interface. This implementation
 * manages the state of the Cursor (i.e., initial, open, closed) and ensures
 * that initialization and shutdown tasks are executed at most once.
 * <p>
 * This implementation computes one element ahead. For instance, during open the
 * first result is computed. A call to {@link #next()} returns this pre-computed
 * element and computes the next one.
 */
public abstract class AbstractCursor<T> implements Cursor<T> {

	/**
	 * Represents the state of a cursor instance
	 */
	private enum State {
		INITIAL, OPEN, CLOSED
	}

	/** The current state */
	private State		state	= State.INITIAL;

	/** The next element to return */
	private T	next;

	/** Computes the next element in the sequence */
	protected abstract Optional<? extends T> computeNext() throws IOException;

	/**
	 * Performs the actual initialization of this cursor (i.e., resource
	 * allocations)
	 * 
	 * @return The first element of the sequence (if any).
	 */
	protected abstract Optional<? extends T> doOpen() throws IOException;

	/**
	 * Performs the actual closing of this cursor (i.e., releasing of resources)
	 */
	protected abstract void doClose() throws IOException;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean hasNext() {
		ensureState(State.OPEN);
		return next != null;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final T next() {
		ensureState(State.OPEN);
		T result = next;
		try {
			next = computeNext().orElse(null);
		}
		catch (IOException ioex) {
			throw new WrappingIOException("Error fetching next element.", ioex);
		}
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final Cursor<T> open() throws IOException {
		ensureState(State.INITIAL);
		this.state = State.OPEN;
		next = doOpen().orElse(null);
		return this;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final void close() throws IOException {
		if ( state == State.CLOSED )
			return;
		state = State.CLOSED;
		doClose();
	}
	
	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean isOpen() {
		return state == State.OPEN;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean isClosed() {
		return state == State.CLOSED;
	}

	/**
	 * Ensures the cursor is in the given state.
	 * 
	 * @param required
	 *            The required state.
	 * @throws IllegalStateException
	 *             If the actual and expected states differ.
	 */
	private void ensureState(State required) throws IllegalStateException {
		if ( state != required )
			throw new IllegalStateException(String.format("Illegal state. Expected: %s, actual: %s.", required, state));
	}

}
