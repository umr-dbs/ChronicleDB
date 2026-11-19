package de.umr.chronicledb.event.store.event;

import de.umr.chronicledb.common.query.range.Range;

import java.util.Objects;

public final class SystemTimeKey implements Comparable<SystemTimeKey> {

    public static Range<Long> mapKeyRange( Range<SystemTimeKey> in ) {

        //should consider application time because aggregations use application time and not system time
        //use materialized aggregates to get min max application time inside window
        //in the visitor
        return new Range<>(in.getLower().systemTime, in.getUpper().systemTime, in.isLowerInclusive(), in.isUpperInclusive() );
    }

    //mapkeyrange function on application time

    //check if  the application time from the response used ?
    public static Range<SystemTimeKey> mapKeyRangeReverse( Range<Long> in ) {

        //need to map the timestamp as well here
        return new Range<>(
            new SystemTimeKey(in.getLower(), in.getLower()),
            new SystemTimeKey(in.getUpper(), in.getUpper()),
            in.isLowerInclusive(),in.isUpperInclusive()
        );


    }

    private final long timestamp;
    private final long systemTime;

    public SystemTimeKey(SystemTimeEvent se) {
        this(se.getT1(), se.getSystemTime());
        //
    }

    public SystemTimeKey(long timestamp, long systemTime) {
        this.timestamp = timestamp;
        this.systemTime = systemTime;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public long getSystemTime() {
        return systemTime;
    }

    @Override
    public int compareTo(SystemTimeKey o) {
        return Long.compare(systemTime, o.systemTime);
//        return cmp != 0 ? cmp : Long.compare(timestamp, o.timestamp);
    }

    @Override
    public String toString() {
        return "SystemTimeKey{" +
                "timestamp=" + timestamp +
                ", systemTime=" + systemTime +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SystemTimeKey that = (SystemTimeKey) o;
        return timestamp == that.timestamp &&
                systemTime == that.systemTime;
    }

    @Override
    public int hashCode() {
        return Objects.hash(timestamp, systemTime);
    }
}
