package de.umr.chronicledb.index.storage;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.impl.MainMemoryContainer;

public class MainMemoryContainerStorage<T> implements ContainerStorage<T>{

    private MainMemoryContainer mainMemoryContainer;
    private Buffer<Long, T> mainMemoryBuffer;

    public MainMemoryContainerStorage(MainMemoryContainer mainMemoryContainer,
                                      Buffer<Long, T> mainMemoryBuffer) {
        this.mainMemoryContainer = mainMemoryContainer;
        this.mainMemoryBuffer = mainMemoryBuffer;
    }

    @Override
    public Container getContainer() {
        return mainMemoryContainer;
    }

    @Override
    public Buffer<Long, T> getBuffer() {
        return mainMemoryBuffer;
    }
}
