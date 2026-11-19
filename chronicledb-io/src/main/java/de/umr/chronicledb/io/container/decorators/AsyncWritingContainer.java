package de.umr.chronicledb.io.container.decorators;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.decorators.base.AbstractAsyncWritingContainer;

/**
 * Delegates update calls to a separate thread.
 */
public final class AsyncWritingContainer extends AbstractAsyncWritingContainer {

	/**
	 * Creates a new AsyncWritingContainer instance
	 * 
	 * @param container
	 *            The underlying container.
	 */
	public AsyncWritingContainer(Container container) {
		super(container);
	}
}
