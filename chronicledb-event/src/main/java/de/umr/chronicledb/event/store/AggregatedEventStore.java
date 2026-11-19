package de.umr.chronicledb.event.store;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeWrapper;
import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.event.Event;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Interface for event stores that provide materialized aggregates, like the
 * {@link TABPlusEventStore}.
 */
public interface AggregatedEventStore extends EventStore {

	/**
	 * {@inheritDoc}
	 */
	@Override
	default Cursor<Event> filter(Range<Long> keyRange, Predicate<Event> predicate)
		throws IllegalStateException, IOException {
		return filter(keyRange, predicate, x -> true);
	}

	/**
	 * Filters the events of this index with the given predicate. The additional
	 * smaPredicate is used to skip sections of the index based on the stored
	 * aggregates. The caller must ensure that the smaPredicate does not prune
	 * parts of the index holding potential matches.
	 * 
	 * @param predicate
	 *            The event predicate.
	 * @param smaPredicate
	 *            The predicate applied to SMAs.
	 * @return The elements falling into the given key-range, satisfying the
	 *         given predicate.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default Cursor<Event> filter(final Predicate<Event> predicate,
		final Predicate<EventAggregationValues> smaPredicate) throws IllegalStateException, IOException {

		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		Optional<Range<Long>> keyRange = getKeyRange();
		if ( keyRange.isPresent() )
			return filter(keyRange.get(), predicate, smaPredicate);
		else {
			return Cursor.emptyCursor();
		}
	}

	/**
	 * Filters the events of the given key range with the given predicate. The
	 * additional smaPredicate is used to skip sections of the index based on
	 * the stored aggregates. The caller must ensure that the smaPredicate does
	 * not prune parts of the index holding potential matches.
	 * 
	 * @param keyRange
	 *            The key range.
	 * @param predicate
	 *            The event predicate.
	 * @param smaPredicate
	 *            The predicate applied to SMAs.
	 * @return The elements falling into the given key-range, satisfying the
	 *         given predicate.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	Cursor<Event> filter(final Range<Long> keyRange,
		final Predicate<Event> predicate,
		final Predicate<EventAggregationValues> smaPredicate) throws IllegalStateException, IOException;

	/**
	 * Computes the given {@link EventAggregate aggregate} over all events of
	 * this index. This method makes use of persistent aggregates if possible.
	 *
	 * @param aggregate
	 *            The aggregate to compute.
	 * @return The computed aggregate value.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default Optional<?> getAggregate(final EventAggregate aggregate)
		throws IllegalStateException, IOException {
		return getAggregates(List.of(aggregate)).getAggregationValue(aggregate);
	}

	/**
	 * Computes the given {@link EventAggregate aggregate} over all events of
	 * the given key-range. This method makes use of persistent aggregates if
	 * possible.
	 *
	 * @param aggregate
	 *            The aggregate to compute.
	 * @return The computed aggregate value for the given key-range.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default Optional<?> getAggregate(Range<Long> keyRange, EventAggregate aggregate)
		throws IllegalStateException, IOException {
		return getAggregates(keyRange, List.of(aggregate)).getAggregationValue(aggregate);
	}

	/**
	 * Computes the given {@link EventAggregate aggregate} over all events of
	 * this index. This method makes use of persistent aggregates if possible.
	 * The given class is used to cast the resulting aggregate value.
	 * 
	 * @param <T>
	 *            The type of the aggregation result.
	 * @param aggregate
	 *            The aggregate to compute.
	 * @param type
	 *            The type of the aggregated value.
	 * @return The computed aggregate value.
	 * @throws IOException
	 * 				On any errors accessing persistent storage.
	 */
	default <T> Optional<T> getAggregate(EventAggregate aggregate, Class<T> type) throws IOException {
		return getAggregate(aggregate).map(type::cast);
	}

	/**
	 * Computes the given {@link EventAggregate aggregate} over all events of
	 * the given key-range. This method makes use of persistent aggregates if
	 * possible. The given class is used to cast the resulting aggregate value.
	 * 
	 * @param <T>
	 *            The type of the aggregation result.
	 * @param keyRange
	 *            The key range.
	 * @param aggregate
	 *            The aggregate to compute.
	 * @param type
	 *            The type of the aggregated value.
	 * @return The computed aggregate value.
	 * @throws IOException
 * 					On any errors accessing persistent storage.
	 */
	default <T> Optional<T> getAggregate(EventAggregate aggregate, Range<Long> keyRange, Class<T> type)
		throws IOException {
		return getAggregate(keyRange, aggregate).map(type::cast);
	}

	/**
	 * Inserts the given value into this index.
	 *
	 * @param value
	 *            The value to insert
	 * @throws IllegalStateException
	 *             If this operation is invoked on a closed index.
	 * @throws IOException
	 *             On any error while performing I/O operations.
	 */
	void insert(SystemTimeWrapper value) throws IOException;

	/**
	 * Computes the given {@link EventAggregate aggregates} over all events of
	 * this index. This method makes use of persistent aggregates if possible.
	 *
	 * @param aggregates
	 *            The aggregates to compute.
	 * @return The computed aggregate values.
	 * @throws IOException
	 *             On any errors accessing persistent storage.
	 */
	default EventAggregationValues getAggregates(List<? extends EventAggregate> aggregates)
		throws IllegalStateException, IOException {
		if ( !isOpen() )
			throw new IllegalStateException("Operation not permitted on closed AggregatedIndex.");

		Optional<Range<Long>> keyRange = getKeyRange();
		if ( keyRange.isPresent() )
			return getAggregates(keyRange.get(), aggregates);
		else {
			return new EventAggregationValues(null, null,null) {
				@Override
				public Optional<?> getAggregationValue(EventAggregate aggregate) throws IllegalArgumentException {
					if ( aggregates.stream().anyMatch( ea -> ea.getAggregateId().equals(aggregate.getAggregateId())  ) )
						return Optional.empty();
					else
						throw new IllegalArgumentException(String.format("No aggregate with id \"%s\"", aggregate.getAggregateId()));
				}
				
			};
		}
	}

	/**
	 * Computes the given {@link EventAggregate aggregates} over all events of
	 * the given key-range. This method makes use of persistent aggregates if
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
	EventAggregationValues getAggregates(Range<Long> keyRange, List<? extends EventAggregate> aggregates)
		throws IllegalStateException, IOException;

}
