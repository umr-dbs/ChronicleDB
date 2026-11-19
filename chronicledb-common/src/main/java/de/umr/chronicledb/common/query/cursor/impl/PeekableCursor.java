package de.umr.chronicledb.common.query.cursor.impl;

import java.io.IOException;

import de.umr.chronicledb.common.query.cursor.Cursor;

/**
 * Wraps a cursor and allows to {@link #peek()}, but not consume the next element.
 */
public final class PeekableCursor<T> implements Cursor<T> {
	
	/**
	 * Wraps the given cursor in a {@link PeekableCursor} if required.
	 * @param <T> The value type.
	 * @param in The input cursor.
	 * @return The wrapped input cursor.
	 */
	public static <T> PeekableCursor<T> wrap( Cursor<T> in ) {
		if ( in instanceof PeekableCursor )
			return (PeekableCursor<T>) in;
		else
			return new PeekableCursor<>(in);
	}
	
	private final Cursor<T> src;
	
	private T next;

	/**
	 * Creates a new PeekableCursor instance
	 * @param src The cursor to wrap
	 */
	public PeekableCursor(Cursor<T> src) {
		this.src = src;
	}

	public T peek() {
		if ( !src.isOpen() )
			throw new IllegalStateException("Illegal state. Expected OPEN.");
		return next;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean hasNext() {
		if ( !src.isOpen() )
			throw new IllegalStateException("Illegal state. Expected OPEN.");
		return next != null;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public T next() {
		T result = next;
		next = src.hasNext() ? src.next() : null;
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public PeekableCursor<T> open() throws IOException {
		src.open();
		next = src.hasNext() ? src.next() : null;
		return this;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return src.isOpen();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isClosed() {
		return src.isClosed();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() throws IOException {
		src.close();
	}
}
