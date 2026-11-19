package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.SortedCursor;
import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.cursor.impl.InMemorySortedCursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.Event;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.SchemaException;
import de.umr.expressions.definition.atomic.Variable;
import org.locationtech.jts.geom.Geometry;

import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

public class FilterUtil {
    public static Range<?> createRange(Attribute.DataType dataType, Comparable<?> lower, Comparable<?> upper, boolean lowerInclusive, boolean upperInclusive) {
        switch (dataType) {
            case BYTE:
                return new Range<>(((Number) lower).byteValue(), ((Number) upper).byteValue(), lowerInclusive, upperInclusive);
            case SHORT:
                return new Range<>(((Number) lower).shortValue(), ((Number) upper).shortValue(), lowerInclusive, upperInclusive);
            case INTEGER:
                return new Range<>(((Number) lower).intValue(), ((Number) upper).intValue(), lowerInclusive, upperInclusive);
            case LONG:
                return new Range<>(((Number) lower).longValue(), ((Number) upper).longValue(), lowerInclusive, upperInclusive);
            case FLOAT:
                return new Range<>(((Number) lower).floatValue(), ((Number) upper).floatValue(), lowerInclusive, upperInclusive);
            case DOUBLE:
                return new Range<>(((Number) lower).doubleValue(), ((Number) upper).doubleValue(), lowerInclusive, upperInclusive);
            default:
                return new Range(lower, upper, lowerInclusive, upperInclusive);
        }
    }

    public static Optional<Attribute> getAttribute(Variable variable, TABPlusEventStoreComponents store) {
        try {
            return Optional.of(store.getSchema().byName(variable.getName()));
        } catch (SchemaException e) {
            return Optional.empty();
        }
    }

    public static Comparable<?> getMin(Attribute attr, SecondaryIndex<?> si) {
        switch (attr.getType()) {
            case BOOLEAN:
                return Boolean.FALSE;
            case BYTE:
                return Byte.MIN_VALUE;
            case SHORT:
                return Short.MIN_VALUE;
            case INTEGER:
                return Integer.MIN_VALUE;
            case LONG:
                return Long.MIN_VALUE;
            case FLOAT:
                return Float.NEGATIVE_INFINITY;
            case DOUBLE:
                return Double.NEGATIVE_INFINITY;
            case STRING:
                return "";
            case GEOMETRY:
        }
        return si.getKeyRange().map(Range::getLower).orElseThrow();
    }

    public static Comparable<?> getMax(Attribute attr, SecondaryIndex<?> si) {
        switch (attr.getType()) {
            case BOOLEAN:
                return Boolean.TRUE;
            case BYTE:
                return Byte.MAX_VALUE;
            case SHORT:
                return Short.MAX_VALUE;
            case INTEGER:
                return Integer.MAX_VALUE;
            case LONG:
                return Long.MAX_VALUE;
            case FLOAT:
                return Float.POSITIVE_INFINITY;
            case DOUBLE:
                return Double.POSITIVE_INFINITY;
            case STRING:
            case GEOMETRY:
        }
        return si.getKeyRange().map(Range::getUpper).orElseThrow();
    }

    public static Optional<Cursor<ComparableKeyValue<SystemTimeKey, TID>>> getSICursor(Attribute attr, TABPlusEventStoreComponents store, Function<SecondaryIndex<?>, Range<?>> keyRange, Range<Long> timeInterval, Predicate<SecondaryIndexEntry<?>> filterPredicate) throws IOException {
        switch (attr.getType()) {
            case BOOLEAN:
                return querySI(Boolean.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case BYTE:
                return querySI(Byte.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case SHORT:
                return querySI(Short.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case INTEGER:
                return querySI(Integer.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case LONG:
                return querySI(Long.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case FLOAT:
                return querySI(Float.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case DOUBLE:
                return querySI(Double.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case STRING:
                return querySI(String.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
            case GEOMETRY:
                return querySI(Geometry.class, attr.getName(), store, keyRange, timeInterval, filterPredicate);
        }
        return Optional.empty();
    }

    private static <K extends Comparable<K>> Optional<Cursor<ComparableKeyValue<SystemTimeKey, TID>>> querySI(Class<K> type, String attr, TABPlusEventStoreComponents store, Function<SecondaryIndex<?>, Range<?>> keyRangeProducer, Range<Long> timeInterval, Predicate<SecondaryIndexEntry<?>> filterPred) throws IOException {
        try {
            return store.getSecondaryIndex(attr, type).map(si -> {
                try {
                    if (!si.getKeyRange().isPresent()) return Cursor.emptyCursor();
                    final Range<K> queryKeyRange = (Range<K>) keyRangeProducer.apply(si);
                    final Optional<Double> estimatedSelectivity = si.estimateSelectivity(queryKeyRange);
                    if (!estimatedSelectivity.isPresent() || estimatedSelectivity.get() > 0.01) return null;
                    return new MapperCursor<>(
                            si.filter(
                                    queryKeyRange,
                                    e -> timeInterval.contains(e.getTimestamp()) && filterPred.test(e)
                            ),
                            sie -> new ComparableKeyValue<>(new SystemTimeKey(sie.getTimestamp(), sie.getSystemTime()), sie.getTid())
                    );
                } catch (IOException e) {
                    throw new WrappingIOException(e);
                }
            });
        } catch (WrappingIOException e) {
            throw e.getCause();
        }
    }

    public static class UnionCursor<T extends Comparable<T>> extends AbstractCursor<T> implements SortedCursor<T> {
        private final SortedCursor<T> a, b;
        private Iterator<T> iterator;

        public UnionCursor(Cursor<T> a, Cursor<T> b) {
            this.a = (a instanceof SortedCursor) ? (SortedCursor<T>) a : new InMemorySortedCursor<>(a);
            this.b = (b instanceof SortedCursor) ? (SortedCursor<T>) b : new InMemorySortedCursor<>(b);
        }

        @Override
        protected Optional<? extends T> computeNext() {
            return iterator.hasNext() ? Optional.of(iterator.next()) : Optional.empty();
        }

        @Override
        protected Optional<? extends T> doOpen() throws IOException {
            a.open();
            b.open();
            iterator = new Iterator<>() {
                private T next, nextA, nextB;

                {
                    nextA = a.hasNext() ? a.next() : null;
                    nextB = b.hasNext() ? b.next() : null;
                    findNext();
                }

                @Override
                public boolean hasNext() {
                    return next != null;
                }

                private void findNext() {
                    if (nextA == null && nextB == null) next = null;
                    else {
                        if (nextA == null) {
                            next = nextB;
                            nextB = b.hasNext() ? b.next() : null;
                        } else if (nextB == null) {
                            next = nextA;
                            nextA = a.hasNext() ? a.next() : null;
                        } else if (nextA.compareTo(nextB) < 0) {
                            next = nextA;
                            nextA = a.hasNext() ? a.next() : null;
                        } else if (nextB.compareTo(nextA) < 0) {
                            next = nextB;
                            nextB = b.hasNext() ? b.next() : null;
                        } else {
                            next = nextA;
                            nextA = a.hasNext() ? a.next() : null;
                            nextB = b.hasNext() ? b.next() : null;
                        }
                    }
                }

                @Override
                public T next() {
                    var temp = next;
                    findNext();
                    return temp;
                }
            };
            return computeNext();
        }

        @Override
        protected void doClose() throws IOException {
            a.close();
            b.close();
        }
    }

    public static class IntersectionCursor<T extends Comparable<T>> extends AbstractCursor<T> implements SortedCursor<T> {
        private final SortedCursor<T> a, b;
        private Iterator<T> iterator;

        public IntersectionCursor(Cursor<T> a, Cursor<T> b) {
            this.a = (a instanceof SortedCursor) ? (SortedCursor<T>) a : new InMemorySortedCursor<>(a);
            this.b = (b instanceof SortedCursor) ? (SortedCursor<T>) b : new InMemorySortedCursor<>(b);
        }

        @Override
        protected Optional<? extends T> computeNext() {
            return iterator.hasNext() ? Optional.of(iterator.next()) : Optional.empty();
        }

        @Override
        protected Optional<? extends T> doOpen() throws IOException {
            a.open();
            b.open();
            iterator = new Iterator<>() {
                private T next, nextA, nextB;

                {
                    nextA = a.hasNext() ? a.next() : null;
                    nextB = b.hasNext() ? b.next() : null;
                    findNext();
                }

                @Override
                public boolean hasNext() {
                    return next != null;
                }

                private void findNext() {
                    if (nextA == null || nextB == null) next = null;
                    else {
                        while (nextA != null && nextA.compareTo(nextB) < 0) {
                            nextA = a.hasNext() ? a.next() : null;
                        }
                        if (nextA == null) {
                            next = null;
                            return;
                        }
                        while (nextB != null && nextB.compareTo(nextA) < 0) {
                            nextB = b.hasNext() ? b.next() : null;
                        }
                        if (nextB == null) {
                            next = null;
                            return;
                        }
                        next = nextA;
                        nextA = a.hasNext() ? a.next() : null;
                        nextB = b.hasNext() ? b.next() : null;
                    }
                }

                @Override
                public T next() {
                    var temp = next;
                    findNext();
                    return temp;
                }
            };
            return computeNext();
        }

        @Override
        protected void doClose() throws IOException {
            a.close();
            b.close();
        }
    }

    public static class ComparableKeyValue<K extends Comparable<K>, V> extends KeyValue<K, V> implements Comparable<ComparableKeyValue<K, V>> {

        public ComparableKeyValue(K k, V v) {
            super(k, v);
        }

        @Override
        public int compareTo(ComparableKeyValue<K, V> o) {
            return getKey().compareTo(o.getKey());
        }
    }

    public static class EventMergeCursor extends AbstractCursor<Event> {

        private final Cursor<SystemTimeEvent> a;
        private final Cursor<SystemTimeEvent> b;
        private ComparableKeyValue<SystemTimeKey, SystemTimeEvent> nextA, nextB;

        public EventMergeCursor(Cursor<SystemTimeEvent> a, Cursor<SystemTimeEvent> b) {
            this.a = a;
            this.b = b;
        }

        @Override
        protected Optional<? extends Event> computeNext() throws IOException {
            if (nextA == null && nextB == null) return Optional.empty();
            final SystemTimeEvent next;
            if (nextA == null) {
                next = nextB.getValue();
                advanceB();
            } else if (nextB == null) {
                next = nextA.getValue();
                advanceA();
            } else {
                if (nextA.compareTo(nextB) < 0) {
                    next = nextA.getValue();
                    advanceA();
                } else {
                    next = nextB.getValue();
                    advanceB();
                }
            }
            return Optional.of(next);
        }

        private void advanceA() {
            if (!a.hasNext()) nextA = null;
            else {
                final SystemTimeEvent event = a.next();
                final SystemTimeKey key = new SystemTimeKey(event.getT1(), event.getSystemTime());
                nextA = new ComparableKeyValue<>(key, event);
            }
        }

        private void advanceB() {
            if (!b.hasNext()) nextB = null;
            else {
                final SystemTimeEvent event = b.next();
                final SystemTimeKey key = new SystemTimeKey(event.getT1(), event.getSystemTime());
                nextB = new ComparableKeyValue<>(key, event);
            }
        }

        @Override
        protected Optional<? extends Event> doOpen() throws IOException {
            a.open();
            b.open();
            advanceA();
            advanceB();
            return computeNext();
        }

        @Override
        protected void doClose() throws IOException {
            a.close();
            b.close();
        }
    }
}
