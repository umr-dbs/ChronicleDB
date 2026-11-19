package de.umr.chronicledb.event.store.event;

import de.umr.event.Event;

import java.util.Objects;

public class SystemTimeWrapper implements SystemTimeEvent {

    protected final Event delegate;

    protected final long systemTime;

    public SystemTimeWrapper(Event delegate, long systemTime) {
        this.delegate = delegate;
        this.systemTime = systemTime;
    }

    @Override
    public long getSystemTime() {
        return systemTime;
    }

    @Override
    public Object get(int i) {
        return delegate.get(i);
    }

    @Override
    public <T> T get(int i, Class<T> aClass) {
        return delegate.get(i, aClass);
    }

    @Override
    public long getT1() {
        return delegate.getT1();
    }

    @Override
    public long getT2() {
        return delegate.getT2();
    }

    @Override
    public int getNumberOfAttributes() {
        return delegate.getNumberOfAttributes();
    }

    @Override
    public Event window(long l, long l1) {
        return delegate.window(l, l1);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SystemTimeWrapper that = (SystemTimeWrapper) o;
        return systemTime == that.systemTime &&
                Objects.equals(delegate, that.delegate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(delegate, systemTime);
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
