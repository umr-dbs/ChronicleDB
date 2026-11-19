package de.umr.chronicledb.index.storage;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.container.Container;

/**
 * Holds the {@link Buffer} and {@link Container} implementation used by
 * an {@link de.umr.chronicledb.index.Index}
 * @param <T> The type managed by the buffer.
 */
public interface ContainerStorage<T> {

    /**
     * @return The container instance to use.
     */
    Container getContainer();

    /**
     * @return The buffer instance to use.
     */
    Buffer<Long, T> getBuffer();

}
