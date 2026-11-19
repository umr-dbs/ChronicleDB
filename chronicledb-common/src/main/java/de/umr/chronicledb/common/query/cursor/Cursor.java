package de.umr.chronicledb.common.query.cursor;

import java.io.IOException;
import java.util.Iterator;

import de.umr.chronicledb.common.query.cursor.impl.EmptyCursor;
import de.umr.chronicledb.common.query.cursor.impl.IteratorCursor;

/**
 * Cursors are the basic abstraction for results obtained from a query. The
 * operate in a pull-based fashion similar to {@link Iterator iterators}.
 * <p>
 * Before using a cursor, it must be opened (cf. {@link #open()}). The contract
 * is that no resources are allocated during construction, but solely during
 * open. This way cursors can be arbitrarily composed.
 * <p>
 * If a cursor is not used anymore, or all results are consumed it must be
 * closed (cf. {@link #close()}) inorder to prevent resource leaks.
 * @param <T>
 */
public interface Cursor<T> extends Iterator<T>, AutoCloseable {


	/**
	 * Wraps an iterator.
	 * 
	 * @param <T>
	 *            The element type.
	 * @param iterator
	 *            The iterator to wrap.
	 * @return A cursor based on the given iterator.
	 */
	static <T> Cursor<T> wrap(Iterator<T> iterator) {
		if ( iterator instanceof  Cursor )
			return (Cursor<T>) iterator;
		else
			return new IteratorCursor<>(iterator);
	}

	/**
	 * @param <T>
	 *            The element type.
	 * @return An empty cursor (i.e., a cursor that provides no items).
	 */
	static <T> Cursor<T> emptyCursor() {
		return new EmptyCursor<>();
	}

	/**
	 * Opens this cursor. That is, brings it into a usable state such that
	 * calls to {@link #hasNext()} and {@link #next()} will succeed. Required
	 * initialization and resource allocation should be placed here and not in a
	 * constructor.
	 * 
	 * @return This cursor.
	 * @throws IOException
	 *             On any I/O error during open.
	 */
	Cursor<T> open() throws IOException;
	
	/**
	 * @return <code>true</code> if this cursor is open, <code>false</code> otherwise.
	 */
	boolean isOpen();
	
	/**
	 * @return <code>true</code> if this cursor is closed, <code>false</code> otherwise.
	 */
	boolean isClosed();

	/**
	 * Closes this cursor and releases any allocated resources. After closing,
	 * calls to {@link #open()}, {@link #next()}, and {@link #hasNext()} will
	 * fail with an {@link IllegalStateException}.
	 * 
	 * {@inheritDoc}
	 */
	void close() throws IOException;

}
