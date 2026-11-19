package de.umr.chronicledb.common.query.cursor.impl;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Predicate;

import de.umr.chronicledb.common.query.cursor.Cursor;

/**
 * Filters the elements of a given cursor only providing those elements that
 * pass the given predicate evaluation.
 * 
 * @param <T>
 *            The element type.
 */
public class FilterCursor<T> extends AbstractCursor<T> {

	/** The input cursor */
	private final Cursor<T>		in;

	/** The predicate */
	private final Predicate<T>	predicate;

	/**
	 * Creates a new FilterCursor instance
	 * 
	 * @param in
	 *            The input cursor
	 * @param predicate
	 *            The predicate
	 */
	public FilterCursor(Cursor<T> in, Predicate<T> predicate) {
		this.in = in;
		this.predicate = predicate;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Optional<T> computeNext() {
		while (in.hasNext()) {
			T check = in.next();
			if ( predicate.test(check) )
				return Optional.of(check);
		}
		return Optional.empty();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Optional<T> doOpen() throws IOException {
		in.open();
		return computeNext();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected void doClose() throws IOException {
		in.close();
	}

}
