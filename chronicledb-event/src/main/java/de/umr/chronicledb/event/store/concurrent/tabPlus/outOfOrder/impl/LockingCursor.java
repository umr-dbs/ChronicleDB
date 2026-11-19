package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;

import java.io.IOException;
import java.util.concurrent.locks.Lock;

public class LockingCursor<Value> implements Cursor<Value> {

    private final Lock lock;

    private final Cursor<Value> src;

    public LockingCursor(Lock lock, Cursor<Value> src) {
        this.lock = lock;
        this.src = src;
    }

    @Override
    public boolean isOpen() {
        return src.isOpen();
    }

    @Override
    public boolean isClosed() {
        return src.isClosed();
    }

    @Override
    public void close() throws IOException {
        if ( src.isClosed() )
            return;
        try {
            src.close();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Cursor<Value> open() throws IOException {
        lock.lock();
        try {
            src.open();
            return this;
        } catch ( IOException | RuntimeException e ) {
            lock.unlock();
            throw e;
        }
    }

    @Override
    public boolean hasNext() {
        return src.hasNext();
    }

    @Override
    public Value next() {
        return src.next();
    }
}
