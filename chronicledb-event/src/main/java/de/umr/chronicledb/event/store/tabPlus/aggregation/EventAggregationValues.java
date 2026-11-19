package de.umr.chronicledb.event.store.tabPlus.aggregation;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;

import java.util.Optional;
import java.util.Set;

/**
 * Wraps {@link AggregationValues} for convenience.
 */
public class EventAggregationValues {

	/**
	 * The aggregate optimizer
	 */
	private final EventAggregationOptimizer	optimizer;

	/**
	 * The compiler used to translate {@link EventAggregate event aggregates} to
	 * executable aggregates (cf. {@link Aggregate}).
	 */
	private final EventAggregateCompiler	compiler;

	/**
	 * The underlying raw aggregate values
	 */
	AggregationValues<SystemTimeEvent>				src;

	/**
	 * Creates a new EventAggregationValues instance
	 * 
	 * @param compiler
	 *            The aggregate compiler.
	 * @param src
	 *            The values to wrap.
	 */
	public EventAggregationValues(EventAggregationOptimizer optimizer, EventAggregateCompiler compiler,
			AggregationValues<SystemTimeEvent> src) {
		this.optimizer = optimizer;
		this.compiler = compiler;
		this.src = src;
	}

	/**
	 * Retrieves the aggreagte value for the given aggregate definition.
	 * 
	 * @param aggregate
	 *            The definition of the aggregate to retrieve.
	 * @return The value for the given aggregate definition.
	 * @throws IllegalArgumentException
	 *             If the given aggregate is not stored.
	 */
	public Optional<?> getAggregationValue(EventAggregate aggregate) throws IllegalArgumentException {
		Set<EventAggregate> optimized = optimizer.optimize(aggregate);
		if ( optimized.size() != 1 )
			throw new UnsupportedOperationException(
					"Optimizations that turn a single into multiple aggregates are not supported.");
		PersistentAggregate<SystemTimeEvent, ?, ?> pa = compiler.compile(optimized.iterator().next());
		return src.getAggregationValue(pa.getAggregateFunction());
	}

	/**
	 * Retrieves the aggreagte value for the given aggregate definition, and
	 * casts the result to the given type.
	 * 
	 * @param aggregate
	 *            The definition of the aggregate to retrieve.
	 * @param clazz
	 *            The result type.
	 * @return The value for the given aggregate definition.
	 * @throws IllegalArgumentException
	 *             If the given aggregate is not stored.
	 */
	public <T> Optional<T> getAggregationValue(EventAggregate aggregate, Class<T> clazz)
			throws IllegalArgumentException {
		return getAggregationValue(aggregate).map(clazz::cast);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return src == null ? "{}" : src.toString();
	}

}
