package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;

import java.io.IOException;

public abstract class AbstractMergeContext<Value> implements OutOfOrderStore.MergeContext<Value> {

    private final Object closeLock = new Object();

    private boolean closed = false;

    @Override
    public final void closeFailure() throws IOException {
        synchronized (closeLock) {
            if ( closed )
                return;
            closed = true;
            failureAction();
        }
    }

    @Override
    public final void closeSuccess() throws IOException {
        synchronized (closeLock) {
            if ( closed )
                return;
            closed = true;
            successAction();
        }
    }

    protected abstract void successAction() throws IOException;
    protected abstract void failureAction() throws IOException;
}
