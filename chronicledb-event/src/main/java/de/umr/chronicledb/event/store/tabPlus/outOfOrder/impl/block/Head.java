package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.io.raw.Block;

import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;

class Head<T> {
    private final Serializer<T> serializer;
    private final Block block;
    private final ByteBuffer bytes;

    Head(Serializer<T> serializer, Block block) {
        this.serializer = serializer;
        this.block = block;
        this.bytes = this.block.getBytes();
        this.bytes.putShort((short) 0);
    }

    short getElementCount() {
        return bytes.getShort(0);
    }

    void clear() {
        this.bytes.position(Short.BYTES);
        this.bytes.putShort(0, (short) 0);
    }

    int append(T value) throws BufferOverflowException {
        int offset = bytes.position();
        serializer.serialize(value, bytes);
        bytes.putShort(0, (short) (bytes.getShort(0) + 1));
        return offset;
    }

    ByteBuffer getReadBuffer() {
        return block.getBytes();
    }

}
