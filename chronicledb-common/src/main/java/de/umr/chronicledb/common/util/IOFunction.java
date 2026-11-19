package de.umr.chronicledb.common.util;

import java.io.IOException;

/**
 * Functional interface for I/O operations
 * @param <T> The input type.
 * @param <R> The result type.
 */
public interface IOFunction<T,R> {

    R apply( T in ) throws IOException;

}
