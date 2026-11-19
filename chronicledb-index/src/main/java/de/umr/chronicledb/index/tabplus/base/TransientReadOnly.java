package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;

/**
 * A {@link ReadOnly} implementation for transient (i.e., right flank)
 * pages.
 */
public final class TransientReadOnly<Key extends Comparable<Key>, Value> implements ReadOnly<Long, TABPlusPage<Key, Value>> {

	/** The predicted id */
	private final long						id;

	/** The page */
	private final TABPlusPage<Key, Value>	page;

	private volatile boolean				closed	= false;

	/**
	 * Creates a new TransientReadOnly instance
	 * 
	 * @param id
	 *            The page id
	 * @param page
	 *            The page
	 */
	public TransientReadOnly(long id, TABPlusPage<Key, Value> page) {
		this.id = id;
		this.page = page;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return !closed;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public Long getKey() {
		return id;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public TABPlusPage<Key, Value> getValue() throws IllegalStateException {
		if ( closed )
			throw new IllegalStateException("GetValue failed. ReadOnly instance already closed.");
		return page;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public void close() {
		if ( closed )
			return;
		closed = true;
	}
}