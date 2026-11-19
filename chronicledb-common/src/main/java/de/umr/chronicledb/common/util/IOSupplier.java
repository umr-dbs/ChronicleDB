package de.umr.chronicledb.common.util;

import java.io.IOException;

/**
 * Supplier interface for I/O operations
 * @param <T> The input type.
 */
public interface IOSupplier<T> {
    T get() throws IOException;
}
