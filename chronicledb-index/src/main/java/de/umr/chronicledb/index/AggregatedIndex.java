package de.umr.chronicledb.index;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;

/**
 * An aggregated index is an extension of an {@link OrderedIndex} in the sense
 * that it stores small materialized aggregates in several granularity of
 * {@link AggregatedIndex#Key key-ranges}. The aggregates can be queried
 * directly (see {@link #getAggregates(Range, List)} or used to support
 * filter-queries (see {@link #filter(Range, Predicate, Predicate)}.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public interface AggregatedIndex<Key extends Comparable<Key>, Value> extends OrderedIndex<Key, Value> {

	/**
	 * @{inheritDoc}
	 */
	@Override
	default Cursor<Value> filter(Range<Key> keyRange, Predicate<Value> predicate)
		throws IllegalStateException, IOException {
		return filter(keyRange, predicate, x -> true);
	}

	/**
	 * Filters the elements of this index with the given predicate. The
	 * additional smaPredicate is used to skip sections of the index based on
	 * the stored aggregates. The caller must ensure that the smaPredicate does
	 * not prune parts of the index holding potential matches.
	 * 
	 * @param predicate
	 *            The element predicate.
	 * @param smaPredicate
	 *            The predicate applied to SMAs.
	 * @return The elements falling into the given key-range, satisfying the
	 *         given predicate.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default Cursor<Value> filter(final Predicate<Value> predicate,
		final Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException {

		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		Optional<Range<Key>> keyRange = getKeyRange();
		if ( keyRange.isPresent() )
			return filter(keyRange.get(), predicate, smaPredicate);
		else {
			return Cursor.emptyCursor();
		}
	}

	/**
	 * Filters the elements of the given key range with the given predicate. The
	 * additional smaPredicate is used to skip sections of the index based on
	 * the stored aggregates. The caller must ensure that the smaPredicate does
	 * not prune parts of the index holding potential matches.
	 * 
	 * @param keyRange
	 *            The key range.
	 * @param predicate
	 *            The element predicate.
	 * @param smaPredicate
	 *            The predicate applied to SMAs.
	 * @return The elements falling into the given key-range, satisfying the
	 *         given predicate.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	Cursor<Value> filter(final Range<Key> keyRange,
		final Predicate<Value> predicate,
		final Predicate<AggregationValues<Value>> smaPredicate) throws IllegalStateException, IOException;

	/**
	 * Computes the given {@link Aggregate aggregate} over all elements of this
	 * index. This method makes use of persistent aggregates if possible.
	 *
	 * @param aggregate
	 *            The aggregate to compute.
	 * @return The computed aggregate value.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default <M, O> Optional<O> getAggregate(final Aggregate<Value, M, O> aggregate)
		throws IllegalStateException, IOException {
		return getAggregates(List.of(aggregate)).getAggregationValue(aggregate);
	}

	/**
	 * Computes the given {@link Aggregate aggregate} over all elements of the
	 * given key-range. This method makes use of persistent aggregates if
	 * possible.
	 *
	 * @param aggregate
	 *            The aggregate to compute.
	 * @return The computed aggregate value for the given key-range.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default <M, O> Optional<O> getAggregate(Range<Key> keyRange, Aggregate<Value, M, O> aggregate)
		throws IllegalStateException, IOException {
		return getAggregates(keyRange, List.of(aggregate)).getAggregationValue(aggregate);
	}

	/**
	 * Computes the given {@link Aggregate aggregates} over all elements of this
	 * index. This method makes use of persistent aggregates if possible.
	 *
	 * @param aggregates
	 *            The aggregates to compute.
	 * @return The computed aggregate values.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default AggregationValues<Value> getAggregates(List<Aggregate<Value, ?, ?>> aggregates)
		throws IllegalStateException, IOException {
		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		Optional<Range<Key>> keyRange = getKeyRange();
		if ( keyRange.isPresent() )
			return getAggregates(keyRange.get(), aggregates);
		else {
			return AggregationValues.empty(aggregates);
		}
	}

	/**
	 * Computes the given {@link Aggregate aggregates} over all elements of the
	 * given key-range. This method makes use of persistent aggregates if
	 * possible.
	 *
	 * @param keyRange
	 *            The key-range to compute the aggregates for.
	 * @param aggregates
	 *            The aggregates to compute.
	 * @return The computed aggregate values for the given key-range.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	AggregationValues<Value> getAggregates(Range<Key> keyRange, List<Aggregate<Value, ?, ?>> aggregates)
		throws IllegalStateException, IOException;
}
