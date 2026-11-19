package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;

import java.util.Iterator;

/**
 * A {@link Cursor} implementation that wraps an iterator.
 * 
 * @param <T>
 *            The type of the enumerated items.
 */
public final class IteratorCursor<T> implements Cursor<T> {

	/**
	 * Represents the state of a cursor instance
	 */
	private enum State {
		INITIAL, OPEN, CLOSED
	}

	/** The iterator src */
	private final Iterator<T> in;

	/** The current state */
	private State state	= State.INITIAL;

	public IteratorCursor(Iterator<T> in) {
		this.in = in;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final boolean hasNext() {
		ensureState(State.OPEN);
		return in.hasNext();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final T next() {
		ensureState(State.OPEN);
		return in.next();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final Cursor<T> open() {
		ensureState(State.INITIAL);
		this.state = State.OPEN;
		return this;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final void close() {
		if ( state == State.CLOSED )
			return;
		state = State.CLOSED;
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