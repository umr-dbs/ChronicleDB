package de.umr.chronicledb.event.store.secondaryIndex;

import de.umr.chronicledb.index.data.TID;

import java.util.Objects;

public class SecondaryIndexEntry<K extends Comparable<K>> {

    private final K key;

    private final long timestamp;

    private final long systemTime;

    private final TID tid;

    public SecondaryIndexEntry(K key, long timestamp, long systemTime, TID tid) {
        this.key = key;
        this.timestamp = timestamp;
        this.systemTime = systemTime;
        this.tid = tid;
    }

    public K getKey() {
        return key;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public long getSystemTime() {
        return systemTime;
    }

    public TID getTid() {
        return tid;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SecondaryIndexEntry<?> that = (SecondaryIndexEntry<?>) o;
        return timestamp == that.timestamp &&
                systemTime == that.systemTime &&
                key.equals(that.key) &&
                tid.equals(that.tid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, timestamp, systemTime, tid);
    }

    @Override
    public String toString() {
        return "SecondaryIndexEntry{" +
                "key=" + key +
                ", timestamp=" + timestamp +
                ", systemTime=" + systemTime +
                ", tid=" + tid +
                '}';
    }
}
