package de.umr.chronicledb.common.query.cursor.impl;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

import de.umr.chronicledb.common.query.cursor.Cursor;

/**
 * Implements a simple map operation based on a {@link Cursor}.
 * 
 * @param <I>
 *            The input type.
 * @param <O>
 *            The output type.
 */
public class MapperCursor<I, O> implements Cursor<O> {

	/** The input cursor */
	private final Cursor<I>			in;

	/** The map function */
	private final Function<I, O>	map;

	/**
	 * Creates a new MapperCursor instance
	 * 
	 * @param in
	 *            The input cursor
	 * @param map
	 *            The map function.
	 */
	public MapperCursor(Cursor<I> in, Function<I, O> map) {
		this.in = in;
		this.map = map;
	}

	@Override
	public Cursor<O> open() throws IOException {
		in.open();
		return this;
	}

	@Override
	public boolean isOpen() {
		return in.isOpen();
	}

	@Override
	public boolean isClosed() {
		return in.isClosed();
	}

	@Override
	public void close() throws IOException {
		in.close();
	}

	@Override
	public boolean hasNext() {
		return in.hasNext();
	}

	@Override
	public O next() {
		return map.apply(in.next());
	}
}
