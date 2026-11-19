package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.ElementOffsetPair;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.OutOfOrderBackend;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Iterator;

public class BlockStore<T> implements OutOfOrderBackend<T> {

    private final Object closeLock = new Object();

    private boolean closed = false;

    private final int blockSize;

    private final BlockFactory blockFactory;

    private final Serializer<T> serializer;

    private final RawBlockIO io;

    private final int maxBlocks;

    private final Head<T> head;

    private long persistentBlockCount;

    private ThreadLocal<RecentBlock> readBlock;

    public BlockStore(Path path, int blockSize, boolean directIO, BlockFactory factory, int capacity, Serializer<T> serializer) throws IOException {
        this.blockSize = blockSize;
        this.blockFactory = factory;
        this.serializer = serializer;
        this.io = new FileChannelBlockIO(path, blockSize, directIO);
        this.maxBlocks = capacity / blockSize;
        this.readBlock = ThreadLocal.withInitial(() -> new RecentBlock(factory.create(blockSize)));
        this.head = new Head<>(serializer, blockFactory.create(blockSize));
        this.persistentBlockCount = io.getNumberOfBlocks();
    }

    @Override
    public int append( T element ) throws IOException {
        ensureOpen();
        int blockOffset;
        try {
            blockOffset = head.append(element);
        } catch ( BufferOverflowException boe ) {
            // Write old block
            io.writeBlock(persistentBlockCount, head.getReadBuffer());

            // Write to next block
            head.clear();

            // Capacity reached?
            persistentBlockCount++;
            if ( persistentBlockCount >= maxBlocks )
                throw boe;

            blockOffset = head.append(element);
        }
        return (int) (persistentBlockCount * blockSize) + blockOffset;
    }

    @Override
    public T getFromOffset(int offset ) throws IOException {
        int blockId = offset / blockSize;
        int blockOffset = offset % blockSize;
        return serializer.deserialize(getBlockBuffer(blockId).position(blockOffset));
    }


    private ByteBuffer getBlockBuffer( int blockId ) throws IOException {
        int cmp = Long.compare(blockId, persistentBlockCount);
        // Head
        if ( cmp == 0) {
            return head.getReadBuffer();
        }
        // Persistent
        else if ( cmp < 0 ){
            return readBlock.get().getBytes(blockId, io);
        }
        // Invalid
        else {
            throw new IllegalArgumentException("Requested block beyond size.");
        }
    }

    @Override
    public Iterator<ElementOffsetPair<T>> iterateWithOffsets() {
        ensureOpen();

        if ( isEmpty() )
            return Collections.emptyIterator();

        return new Iterator<>() {

            private int currentBlockOffset = 0;

            private int nextBlockId = 0;

            private int nextElementId = 0;

            private int currentElementCount = 0;

            private ByteBuffer currentBuffer;

            private ElementOffsetPair<T> next = computeNext();

            private ElementOffsetPair<T> computeNext() {
                if ( nextElementId < currentElementCount ) {
                    nextElementId++;
                    final int offset = currentBlockOffset + currentBuffer.position();
                    return new ElementOffsetPair<>(serializer.deserialize(currentBuffer),offset);
                }


                // roll-over
                try {
                    currentBuffer = getBlockBuffer(nextBlockId);
                } catch ( IOException ioex ) {
                    throw new WrappingIOException(ioex);
                } catch ( IllegalArgumentException iae ) {
                    return null;
                }

                currentBuffer.position(0);
                nextElementId = 0;
                currentElementCount = currentBuffer.getShort();
                currentBlockOffset = nextBlockId*blockSize;
                nextBlockId++;
                return computeNext();
            }


            @Override
            public boolean hasNext() {
                return next != null;
            }

            @Override
            public ElementOffsetPair<T> next() {
                ElementOffsetPair<T> result = next;
                next = computeNext();
                return result;
            }
        };
    }

    public void clear() throws IOException {
        ensureOpen();
        io.clear();
        head.clear();
        persistentBlockCount = 0;
        readBlock = ThreadLocal.withInitial(() -> new RecentBlock(blockFactory.create(blockSize)));
    }

    public boolean isEmpty() {
        ensureOpen();
        return persistentBlockCount == 0 && head.getElementCount() == 0;
    }

    private void ensureOpen() {
        if ( closed )
            throw new IllegalStateException("Operation not permitted on closed BlockStore");
    }

    @Override
    public void close() throws IOException {
        synchronized (closeLock) {
            if ( closed )
                return;
            closed = true;

            if ( head.getElementCount() > 0 )
                io.writeBlock(persistentBlockCount++, head.getReadBuffer());
            this.io.close();
        }
    }

    public boolean isOpen() {
        return !closed;
    }

}
