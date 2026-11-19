package de.umr.chronicledb.event.store.snapshot;

public interface SystemTimeSequenceProvider {
    void loadSystemTimeSequence(Long value);
    Long getLastSystemTimeSequence();
    Long getNextSystemTimeSequence();
}
