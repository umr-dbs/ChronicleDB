package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.IOFunction;
import de.umr.chronicledb.common.util.IOSupplier;
import de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder.ConcurrentOutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.ElementOffsetPair;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.OutOfOrderBackend;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Predicate;

/**
 * This class turns {@link OutOfOrderBackend} based out-of-order stores in to concurrent stores.
 * The requirements on the implementing stores are as follows:
 * - New inserts are allowed while queries are running
 * - The backend must allow multiple readers and one writer concurrently
 * The mechanism of synchronizing access is as follows:
 * - We allow 1 concurrent insert at a time.
 * - If a merge is running, not inserts are allowed
 * - If a merge is active, queries may be active concurrently as the backing store is not modified.
 * - After a successful merge, the backend is cleared. At this point we do not allow any active queries
 * or inserts.
 * @param <Key> The key type.
 * @param <Value> The value type.
 */
abstract class AbstractConcurrentStoreBackedOutOfOrderQueue<Key extends Comparable<Key>, Value>
        implements ConcurrentOutOfOrderStore<Key,Value> {

    // We need two locks in order to allow inserts during active queries
    private final ReentrantReadWriteLock writeLock = new ReentrantReadWriteLock();
    private final ReentrantReadWriteLock queryLock = new ReentrantReadWriteLock();

    /** The actual store */
    private final OutOfOrderStore<Key,Value> delegate;

    public AbstractConcurrentStoreBackedOutOfOrderQueue(OutOfOrderBackend<Value> backend, IOFunction<OutOfOrderBackend<Value>, OutOfOrderStore<Key,Value>> factory) throws IOException {
        var be = new OutOfOrderBackend<Value>() {
            final OutOfOrderBackend<Value> delegate = backend;

            @Override
            public boolean isEmpty() {
                return delegate.isEmpty();
            }

            @Override
            public boolean isOpen() {
                return delegate.isOpen();
            }

            @Override
            public synchronized int append(Value element) throws BufferOverflowException, IOException {
                // appends are synchronized on the top-level
                return delegate.append(element);
            }

            @Override
            public void clear() throws IOException {
                // No inserts and no active queries when clearing
                // Clearing is the last step after a successful merge.
                try {
                    writeLock.writeLock().lock();
                    queryLock.writeLock().lock();
                    delegate.clear();
                } finally {
                    writeLock.writeLock().unlock();
                    queryLock.writeLock().unlock();
                }
            }

            @Override
            public Value getFromOffset(int offset) throws IOException {
                return delegate.getFromOffset(offset);
            }

            @Override
            public Iterator<ElementOffsetPair<Value>> iterateWithOffsets() throws IOException {
                return delegate.iterateWithOffsets();
            }

            @Override
            public Iterator<Value> iterate() throws IOException {
                return delegate.iterate();
            }

            @Override
            public void close() throws IOException {
                delegate.close();
            }
        };
        this.delegate = factory.apply(be);
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public void insert(Value value) throws IllegalStateException, IOException, BufferOverflowException {
        // One insert at a time - no interfering merges
        try {
            writeLock.writeLock().lock();
            delegate.insert(value);
        } finally {
            writeLock.writeLock().unlock();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MergeContext<Value> merge() {
        // No inserts during an active merge - the lock is obtained when
        // opening the merge cursor and released when closing.
        return new LockingMergeContext<>(writeLock.writeLock(), delegate.merge());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void close() throws IOException {
        try {
            writeLock.writeLock().lock();
            queryLock.writeLock().lock();
            delegate.close();
        } finally {
            writeLock.writeLock().unlock();
            queryLock.writeLock().unlock();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Range<Key>> getKeyRange() {
        try {
            queryLock.readLock().lock();
            return delegate.getKeyRange();
        } finally {
            queryLock.readLock().unlock();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
        return lockOneShotQuery(() -> delegate.getAggregates(keyRange,aggregates));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public <M, O> Optional<O> getAggregate(Aggregate<Value, M, O> aggregate) throws IllegalStateException, IOException {
        return lockOneShotQuery(() -> delegate.getAggregate(aggregate));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public <M, O> Optional<O> getAggregate(Range<Key> keyRange, Aggregate<Value, M, O> aggregate) throws IllegalStateException, IOException {
        return lockOneShotQuery(() -> delegate.getAggregate(keyRange, aggregate));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AggregationValues<Value> getAggregates(List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
        return lockOneShotQuery(() -> delegate.getAggregates(aggregates));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Value> getFirst(Key key) throws IllegalStateException, IOException {
        return lockOneShotQuery(() -> delegate.getFirst(key));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.filter(keyRange, predicate) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Predicate<Value> predicate, Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.filter(predicate, smaPredicate) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate, Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.filter(keyRange, predicate, smaPredicate) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> scan(Range<Key> range) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.scan(range));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.filter(predicate));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> get(Key key) throws IllegalStateException, IOException {
        return lockCursorQuery(() -> delegate.get(key));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Cursor<Value> scan() throws IllegalStateException, IOException {
        return lockCursorQuery(delegate::scan);
    }

    /**
     * Obtains a query lock for one-shot-queries. Those queries
     * compute a single result in one go (in contrast to cursor
     * based queries).
     * @param func The function that creates the query result
     * @param <T> The result type.
     * @return The query result.
     * @throws IOException On any error obtaining the query results.
     */
    private <T> T lockOneShotQuery(IOSupplier<T> func) throws IOException {
        try {
            queryLock.readLock().lock();
            return func.get();
        } finally {
            queryLock.readLock().unlock();
        }
    }

    /**
     * Helper method. See {@link #lockCursorQuery(IOSupplier, Lock)}
     * @param func The function that creates the query result
     * @param <T> The result's element type.
     * @return The cursor providing the query results.
     * @throws IOException On any error obtaining the query results.
     */
    private <T> Cursor<T> lockCursorQuery(IOSupplier<Cursor<T>> func ) throws IOException {
        return lockCursorQuery(func, queryLock.readLock() );
    }

    /**
     * Depending of whether active queries require the underlying backend
     * to hold the query results or not, this method may use the given lock
     * to ensure that the backend is no cleared until the result cursor is closed.
     * @param func The function that creates the query result
     * @param lock The lock.
     * @param <T> The result's element type.
     * @return The cursor providing the query results.
     * @throws IOException On any error obtaining the query results.
     */
    protected abstract <T> Cursor<T> lockCursorQuery(IOSupplier<Cursor<T>> func, Lock lock ) throws IOException;

    @Override
    public boolean mergeOnClose() {
        return delegate.mergeOnClose();
    }

    @Override
    public boolean isMergeCursorOrdered() {
        return delegate.isMergeCursorOrdered();
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }
}
