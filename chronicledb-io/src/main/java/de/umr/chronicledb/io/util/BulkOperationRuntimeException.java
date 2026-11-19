package de.umr.chronicledb.io.util;

/**
 * Summarizes the exceptions occurred during a bulk operation. Those are
 * accessible via the {@link #getSuppressed()} method.
 */
public class BulkOperationRuntimeException extends RuntimeException {

	/** The serialVersionUID */
	private static final long serialVersionUID = 1L;

	/**
	 * Creates a new BulkOperationRuntimeException instance
	 * 
	 * @param message A description of the underlying errors.
	 */
	public BulkOperationRuntimeException(String message, Iterable<RuntimeException> exceptions) {
		super(message);
		exceptions.forEach(this::addSuppressed);
	}

}
