package de.umr.chronicledb.event.store.event;

import de.umr.event.impl.SimpleEvent;

import java.util.Arrays;
import java.util.Objects;

public final class SimpleSystemTimeEvent implements SystemTimeEvent {

    private final long systemTime;
    private final Object[] payload;
    private final long t1;
    private final long t2;

    public SimpleSystemTimeEvent(Object[] payload, long systemTime,  long t1, long t2) {
        this.systemTime = systemTime;
        this.payload = payload;
        this.t1 = t1;
        this.t2 = t2;
    }

    public SimpleSystemTimeEvent(Object[] payload, long systemTime, long timestamp) {
        this.systemTime = systemTime;
        this.payload = payload;
        this.t1 = timestamp;
        this.t2 = timestamp + 1L;
    }

    @Override
    public long getSystemTime() {
        return systemTime;
    }

    @Override
    public SimpleEvent window(long t1, long t2) {
        return new SimpleEvent(this.payload, t1, t2);
    }

    @Override
    public Object get(int index) {
        return this.payload[index];
    }

    @Override
    public <T> T get(int index, Class<T> clazz) {
        return clazz.cast(this.payload[index]);
    }

    @Override
    public long getT1() {
        return this.t1;
    }

    @Override
    public long getT2() {
        return this.t2;
    }

    @Override
    public int getNumberOfAttributes() {
        return this.payload.length;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SimpleSystemTimeEvent that = (SimpleSystemTimeEvent) o;
        return systemTime == that.systemTime &&
                t1 == that.t1 &&
                t2 == that.t2 &&
                Arrays.equals(payload, that.payload);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(systemTime, t1, t2);
        result = 31 * result + Arrays.hashCode(payload);
        return result;
    }

    @Override
    public long getStartingSystemTime(){
        return systemTime;
    }

    @Override
    public long getEndingSystemTime(){
        return systemTime;
    }
}
