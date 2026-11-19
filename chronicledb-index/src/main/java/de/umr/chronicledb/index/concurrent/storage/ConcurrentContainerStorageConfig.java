package de.umr.chronicledb.index.concurrent.storage;

import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBuffer;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.impl.ConcurrentContainerBufferBackend;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainerFactory;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Function;

public interface ConcurrentContainerStorageConfig extends ContainerStorageConfig {

    static ConcurrentContainerStorageConfig create(final ConcurrentContainerFactory cf, final ConcurrentBufferFactory bf) {

        return new ConcurrentContainerStorageConfig() {
            @Override
            public <T> ConcurrentContainerStorage<T> createStorage(Path dir, String name, BlockFactory blockFactory, int blockSize, int bufferSize, Function<Block, T> deserialize, Function<T, Block> serialize) throws IOException {
                final ConcurrentContainer con = cf.create(dir,name,blockFactory,blockSize);
                final ConcurrentBuffer<Long,T> buf = bf.create(bufferSize, new ConcurrentContainerBufferBackend<T>(con,deserialize,serialize));

                return new ConcurrentContainerStorage<T>() {
                    @Override
                    public ConcurrentContainer getContainer() {
                        return con;
                    }

                    @Override
                    public ConcurrentBuffer<Long, T> getBuffer() {
                        return buf;
                    }
                };
            }
        };
    }


    @Override
    <T> ConcurrentContainerStorage<T> createStorage(Path dir, String name, BlockFactory blockFactory, int blockSize, int bufferSize, Function<Block,T> deserialize, Function<T,Block> serialize) throws IOException;
}
