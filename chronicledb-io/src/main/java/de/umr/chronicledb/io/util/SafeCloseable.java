package de.umr.chronicledb.io.util;

import java.io.Closeable;
import java.io.IOException;

/**
 * This interface ensures exactly once semantics for {@link #close() closing}
 * I/O related resources.
 */
public interface SafeCloseable extends Closeable {

	/**
	 * Closes this instance.
	 *
	 * <p>
	 * After closing this instance, any further attempt to invoke operations
	 * upon it will cause an {@link IllegalStateException} to be thrown.
	 *
	 * <p>
	 * If this instance is already closed then invoking this method has no
	 * effect.
	 *
	 * <p>
	 * This method may be invoked at any time. If some other thread has already
	 * invoked it, however, then another invocation will block until the first
	 * invocation is complete, after which it will return without effect.
	 * </p>
	 *
	 * @throws IOException
	 *             If an I/O error occurs
	 */
	@Override
	void close() throws IOException;

	/**
	 * Tells whether or not this instance is open.
	 * 
	 * @return {@code true} if, and only if, this channel is open
	 */
	boolean isOpen();

}
