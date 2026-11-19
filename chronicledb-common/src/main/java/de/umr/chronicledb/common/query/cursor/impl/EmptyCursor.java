package de.umr.chronicledb.common.query.cursor.impl;

import java.util.Optional;

/**
 * 
 */
public final class EmptyCursor<T> extends AbstractCursor<T> {

	/**
	 * Creates a new EmptyCursor instance
	 */
	public EmptyCursor() {
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Optional<T> computeNext() {
		return Optional.empty();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Optional<T> doOpen() {
		return Optional.empty();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected void doClose() {
	}

}
