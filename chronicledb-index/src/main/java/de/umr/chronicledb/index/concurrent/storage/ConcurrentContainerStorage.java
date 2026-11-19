package de.umr.chronicledb.index.concurrent.storage;

import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;

public interface ConcurrentContainerStorage<T> extends ContainerStorage<T> {

    @Override
    ConcurrentContainer getContainer();

    @Override
    ConcurrentBuffer<Long, T> getBuffer();
}
