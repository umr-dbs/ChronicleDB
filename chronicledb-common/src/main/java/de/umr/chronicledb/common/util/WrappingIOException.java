package de.umr.chronicledb.common.util;

import java.io.IOException;

/**
 * Wraps an {@link IOException} into a {@link RuntimeException}. This class
 * should be used to propagate IO errors in situations that do not allow
 * throwing checked exceptions.
 */
public class WrappingIOException extends RuntimeException {

	/** The serialVersionUID */
	private static final long serialVersionUID = 1L;

	/**
	 * Creates a new WrappingIOException instance
	 * 
	 * @param cause
	 *            The actual IO error.
	 */
	public WrappingIOException(IOException cause) {
		super(cause);
	}

	/**
	 * Creates a new WrappingIOException instance
	 * 
	 * @param message
	 *            A message describing the actual error.
	 * @param cause
	 *            The actual IO error.
	 */
	public WrappingIOException(String message, IOException cause) {
		super(message, cause);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized IOException getCause() {
		return (IOException) super.getCause();
	}

}