package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractMergeContext;

import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.locks.Lock;

public class LockingMergeContext<Value> extends AbstractMergeContext<Value> {

    private final Lock lock;

    private final OutOfOrderStore.MergeContext<Value> src;

    public LockingMergeContext(Lock lock, OutOfOrderStore.MergeContext<Value> src) {
        this.lock = lock;
        this.src = src;
        this.lock.lock();
    }

    @Override
    protected void successAction() throws IOException {
        src.closeSuccess();
        lock.unlock();
    }

    @Override
    protected void failureAction() throws IOException {
        src.closeFailure();
        lock.unlock();
    }

    @Override
    public Iterator<Value> iterate() throws IOException {
        return src.iterate();
    }
}
