package de.umr.chronicledb.index.storage;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.impl.MainMemoryMapBuffer;
import de.umr.chronicledb.io.container.impl.MainMemoryContainer;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.nio.file.Path;
import java.util.function.Function;

public class MainMemoryContainerStorageConfig implements ContainerStorageConfig {

    @Override
    public <T> ContainerStorage<T> createStorage(
            Path dir,
            String name,
            BlockFactory blockFactory,
            int blockSize,
            int bufferSize,
            Function<Block, T> deserialize,
            Function<T, Block> serialize) {

        final MainMemoryContainer container = new MainMemoryContainer();
        final Buffer<Long, T> buffer = new MainMemoryMapBuffer<>();
        return new MainMemoryContainerStorage<>(container, buffer);
    }
}
