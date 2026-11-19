package de.umr.chronicledb.event.store.snapshot;

import java.util.concurrent.atomic.AtomicLong;

public class SystemTimeSequenceLong implements SystemTimeSequenceProvider {

    private final static AtomicLong systemTimeSequence = new AtomicLong(-1);

    @Override
    public void loadSystemTimeSequence(Long value) {
        systemTimeSequence.set(value);
    }

    @Override
    public Long getLastSystemTimeSequence() {
        return systemTimeSequence.get();
    }

    @Override
    public Long getNextSystemTimeSequence() {
        return systemTimeSequence.incrementAndGet();
    }
}
