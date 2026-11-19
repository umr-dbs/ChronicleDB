package de.umr.chronicledb.io.util;

import java.io.IOException;

/**
 * 
 */
public class BulkOperationIOException extends IOException {

	/** The serialVersionUID */
	private static final long serialVersionUID = 1L;

	/**
	 * Creates a new BulkOperationRuntimeException instance
	 * 
	 * @param message A description of the underlying errors.
	 */
	public BulkOperationIOException(String message, Iterable<Exception> exceptions) {
		super(message);
		exceptions.forEach(this::addSuppressed);
	}
}
