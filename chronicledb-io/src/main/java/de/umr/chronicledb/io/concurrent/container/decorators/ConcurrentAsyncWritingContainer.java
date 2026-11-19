package de.umr.chronicledb.io.concurrent.container.decorators;

import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.decorators.base.AbstractAsyncWritingContainer;

/**
 * Delegates update calls to a separate thread.
 */
public final class ConcurrentAsyncWritingContainer extends AbstractAsyncWritingContainer implements ConcurrentContainer {

	/**
	 * Creates a new ConcurrentAsyncWritingContainer instance
	 * 
	 * @param container
	 *            The underlying container.
	 */
	public ConcurrentAsyncWritingContainer(ConcurrentContainer container) {
		super(container);
	}

}
