package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * In-memory out-of-order store implementation. This implementation uses a
 * sorted set to store data in ascending key-order. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public abstract class AbstractInMemoryOutOfOrderQueue<Key extends Comparable<Key>, Value> implements OutOfOrderStore<Key, Value> {

	private static final Logger log = LogManager.getLogger();

	private static final BufferOverflowException OVERFLOW = new BufferOverflowException();

	/** The key extractor */
	private final Function<Value, Key> keyFunc;

	private final AtomicInteger elementCount = new AtomicInteger();

	private final Supplier<NavigableSet<KeyValue<ElementOffsetPair<Key>, Value>>> storageFactory;

	private final int maxSize;


	/** The actual elements */
	private NavigableSet<KeyValue<ElementOffsetPair<Key>, Value>> elements;



	/**
	 * Creates a new ImMemoryOutOfOrderQueue instance
	 */
	protected AbstractInMemoryOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, int maxSize,
										   Function<
												   Comparator<KeyValue<ElementOffsetPair<Key>, Value>>,
												   NavigableSet<KeyValue<ElementOffsetPair<Key>, Value>>
										   > storageFactory) {
		log.info("Creating new in-memory out-of-order store. Capacity: {}.", maxSize);
		this.keyFunc = valueDesc.getKeyFunc();
		this.maxSize = maxSize;
		Comparator<KeyValue<ElementOffsetPair<Key>, Value>> comp = Comparator
				.comparing((KeyValue<ElementOffsetPair<Key>, Value> l) -> l.getKey().getElement())
				.thenComparingInt(l -> l.getKey().getOffset());

		this.storageFactory = () -> storageFactory.apply(comp);
		this.elements = this.storageFactory.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean mergeOnClose() {
		return true;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isMergeCursorOrdered() {
		return true;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public OutOfOrderStore.MergeContext<Value> merge() {
		return new MergeContext();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void insert(Value value) throws IllegalStateException, BufferOverflowException {
		if ( elementCount.get() >= maxSize )
			throw OVERFLOW;
		final Key key = keyFunc.apply(value);
		if ( log.isTraceEnabled() )
			log.trace("Inserting item: {} -> {}.", key, value);
		ElementOffsetPair<Key> p = new ElementOffsetPair<>(key,elementCount.incrementAndGet());
		elements.add(new KeyValue<>(p, value));
	}


	/**
	 * {@inheritDoc}
	 */
	@Override
	public final Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate,
									  Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException {
		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		return Cursor.wrap(extractRange(keyRange).stream()
				.map(KeyValue::getValue)
				.filter(predicate)
				.collect(Collectors.toCollection(ArrayList::new)).iterator());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public final AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates)
			throws IllegalStateException, IOException {
		if (!isOpen())
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		try (Cursor<Value> vIter = new MapperCursor<>(Cursor.wrap(extractRange(keyRange).iterator()), KeyValue::getValue).open() ) {
			return AggregationValues.create(aggregates, vIter);
		}
	}

	private NavigableSet<KeyValue<ElementOffsetPair<Key>, Value>> extractRange(Range<Key> keyRange) {
		ElementOffsetPair<Key> lower = new ElementOffsetPair<>(keyRange.getLower(),keyRange.isLowerInclusive() ? 0 : Integer.MAX_VALUE);
		ElementOffsetPair<Key> upper = new ElementOffsetPair<>(keyRange.getUpper(),keyRange.isUpperInclusive() ? Integer.MAX_VALUE : 0 );
		return elements.subSet(
				new KeyValue<>(lower, null),
				keyRange.isLowerInclusive(),
				new KeyValue<>(upper, null),
				keyRange.isUpperInclusive());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Range<Key>> getKeyRange() {
		if ( elements.isEmpty() )
			return Optional.empty();
		return Optional.of(new Range<>(
				elements.first().getKey().getElement(),
				elements.last().getKey().getElement(),
				true,
				true));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() {
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return true;
	}

	/*
	 * 
	 * INNER CLASSES
	 * 
	 */

	/**
	 * Implementation of the {@link MergeContext}. The iterator directly operates on
	 * {@link AbstractInMemoryOutOfOrderQueue#elements}. If the merge was successful,
	 * a new queue is created such that running queries are still able to obtain their results.
	 */
	private class MergeContext extends AbstractMergeContext<Value> {

		@Override
		protected void successAction() {
			elements = storageFactory.get();
			elementCount.set(0);
		}

		@Override
		protected void failureAction() {
		}

		@Override
		public Iterator<Value> iterate() {
			return new Iterator<>() {
				final Iterator<KeyValue<ElementOffsetPair<Key>, Value>> src = elements.iterator();

				@Override
				public boolean hasNext() {
					return src.hasNext();
				}

				@Override
				public Value next() {
					return src.next().getValue();
				}
			};
		}
	}
}
