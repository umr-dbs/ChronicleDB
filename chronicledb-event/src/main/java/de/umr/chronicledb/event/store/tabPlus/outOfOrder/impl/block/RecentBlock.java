package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block;

import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.RawBlockIO;

import java.io.IOException;
import java.nio.ByteBuffer;

class RecentBlock {
    private long id;
    private final Block block;
    private final ByteBuffer bytes;

    RecentBlock(Block block) {
        this.id = Long.MIN_VALUE;
        this.block = block;
        this.bytes = block.getBytes();
    }

    public ByteBuffer getBytes(long blockId, RawBlockIO io) throws IOException {
        if ( id != blockId ) {
            io.readBlock(blockId, block);
            id = blockId;
        }
        return bytes;
    }
}
