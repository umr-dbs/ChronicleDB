package de.umr.chronicledb.common.util;

import java.io.IOException;

/**
 * Consumer interface for I/O operations
 * @param <T> The input type.
 */
@FunctionalInterface
public interface IOConsumer<T> {
    void accept(T t) throws IOException;
}
