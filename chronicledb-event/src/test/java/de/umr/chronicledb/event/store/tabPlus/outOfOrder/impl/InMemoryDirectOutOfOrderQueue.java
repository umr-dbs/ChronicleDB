package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.FilterCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractMergeContext;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * In-memory out-of-order store implementation. This implementation uses a
 * sorted set to store data in ascending key-order. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public class InMemoryDirectOutOfOrderQueue<Key extends Comparable<Key>, Value> implements OutOfOrderStore<Key, Value> {

	private static final Logger log = LogManager.getLogger();

	private static final BufferOverflowException OVERFLOW = new BufferOverflowException();

	/**
	 * The key extractor
	 */
	private final Function<Value, Key> keyFunc;

	/**
	 * The actual elements
	 */
	private final List<Value> elements;

	private final int maxSize;

	/**
	 * Creates a new ImMemoryOutOfOrderQueue instance
	 */
	public InMemoryDirectOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, int maxSize) {
		log.info("Creating new in-memory out-of-order store. Capacity: {}.", maxSize);
		this.keyFunc = valueDesc.getKeyFunc();
		this.maxSize = maxSize;
		this.elements = new ArrayList<>(maxSize);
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
		return false;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public MergeContext<Value> merge() {
		return new Merger();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void insert(Value value) throws IllegalStateException, BufferOverflowException {
		if (elements.size() >= maxSize)
			throw OVERFLOW;
		if (log.isTraceEnabled())
			log.trace("Inserting item: {}.", value);
		elements.add(value);
	}

	@Override
	public Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate, Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException {
		Predicate<Value> keyPred = v -> keyRange.contains(keyFunc.apply(v));

		return Cursor.wrap(elements.stream()
				.filter(keyPred.and(predicate))
				.sorted(Comparator.comparing(keyFunc))
				.collect(Collectors.toCollection(ArrayList::new))
				.iterator());
	}

	@Override
	public AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates) throws IllegalStateException, IOException {
		try ( Cursor<Value> vIter = new FilterCursor<>(Cursor.wrap(elements.iterator()), v -> keyRange.contains(keyFunc.apply(v))).open() ) {
			return AggregationValues.create(aggregates, vIter);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Range<Key>> getKeyRange() {
		if (elements.isEmpty())
			return Optional.empty();


		Key min = null;
		Key max = null;
		for (Value v : elements) {
			Key key = keyFunc.apply(v);
			if (min == null)
				min = max = key;
			else if (key.compareTo(min) < 0)
				min = key;
			else if (key.compareTo(max) > 0)
				max = key;
		}

		return Optional.of(new Range<>(
				min,
				max,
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

	private enum MergerState {
		INITIAL, OPEN, CLOSED
	}

	/**
	 * Implementation of the {@link MergeCursor}. This cursor directly operates on
	 * {@link InMemoryDirectOutOfOrderQueue#elements}. If the merge was successful,
	 * {@link InMemoryDirectOutOfOrderQueue#elements} is cleared. To guarantee
	 * correctness, {@link InMemoryDirectOutOfOrderQueue#elements} MUST NOT be modified
	 * while this cursor is open.
	 */
	class Merger extends AbstractMergeContext<Value> {

		@Override
		protected void successAction() throws IOException {
			elements.clear();
		}

		@Override
		protected void failureAction() throws IOException {
		}

		@Override
		public Iterator<Value> iterate() {
			return elements.iterator();
		}
	}
}
