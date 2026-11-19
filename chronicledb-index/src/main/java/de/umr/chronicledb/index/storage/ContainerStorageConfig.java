package de.umr.chronicledb.index.storage;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.ContainerBufferBackend;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Function;

public interface ContainerStorageConfig {

    static ContainerStorageConfig create( final ContainerFactory cf, final BufferFactory bf) {

        return new ContainerStorageConfig() {
            @Override
            public <T> ContainerStorage<T> createStorage(Path dir, String name, BlockFactory blockFactory, int blockSize, int bufferSize, Function<Block, T> deserialize, Function<T, Block> serialize) throws IOException {
                    final Container con = cf.create(dir,name, blockFactory, blockSize);
                    final Buffer<Long,T> buf = bf.create(bufferSize, new ContainerBufferBackend<T>(con,deserialize,serialize));

                    return new ContainerStorage<T>() {

                        @Override
                        public Container getContainer() {
                            return con;
                        }

                        @Override
                        public Buffer<Long, T> getBuffer() {
                            return buf;
                        }
                    };
            }
        };
    }



    <T> ContainerStorage<T> createStorage(Path dir, String name, BlockFactory blockFactory, int blockSize, int bufferSize, Function<Block,T> deserialize, Function<T,Block> serialize) throws IOException;
}
