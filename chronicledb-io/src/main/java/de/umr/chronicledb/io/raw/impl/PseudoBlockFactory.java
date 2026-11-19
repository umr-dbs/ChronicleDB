package de.umr.chronicledb.io.raw.impl;

import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

import java.nio.ByteBuffer;

public class PseudoBlockFactory implements BlockFactory {
    @Override
    public Block create(int blockSize) {
        return new PseudoBlock();
    }

    @Override
    public Block fromBytes(ByteBuffer buffer) {
        return new PseudoBlock();
    }

    public static class PseudoBlock implements Block{

        @Override
        public int getSize() {
            return 1000;
        }

        @Override
        public ByteBuffer getBytes() {
            return ByteBuffer.allocate(1000);
        }
    }
}
