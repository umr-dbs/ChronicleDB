package de.umr.chronicledb.event.store.tabPlus.aggregation;

import de.umr.chronicledb.event.store.AggregatedEventStore;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.EventSchema;

import java.util.*;

/**
 * Configures the set of aggregates to materialize within an
 * {@link AggregatedEventStore}. This configuration allows to add aggregates via
 * the builder pattern (cf. {@link #addAggregate(EventAggregate)}).
 */
public final class EventAggregationConfig {

	/**
	 * @return An empty configuration
	 */
	public static EventAggregationConfig create() {
		return new EventAggregationConfig();
	}

	/**
	 * The set of aggreagtes
	 */
	private final Set<EventAggregate> eventAggregates = new HashSet<>();

	/**
	 * Creates a new EventAggregationConfig instance
	 */
	private EventAggregationConfig() {
	}

	/**
	 * Adds the given aggregate to this configuration.
	 * 
	 * @param aggregate
	 *            The aggregate to add
	 * @return This config
	 */
	public EventAggregationConfig addAggregate(EventAggregate aggregate) {
		this.eventAggregates.add(aggregate);
		return this;
	}
	
	/**
	 * @return The aggregates.
	 */
	public Set<EventAggregate> getAggregates() {
		return eventAggregates;
	}


	/**
	 * Translates the given EventAggregationConfig into a plain aggregation config.
	 *
	 * @param schema
	 *            The schema of the underlying events.
	 * @return The aggregation config reflecting this configuration
	 */
	public AggregationConfig<SystemTimeEvent> createAggregationConfig(EventSchema schema) {
		// We use a set here to account for compiler interal optimizations.
		Set<PersistentAggregate<SystemTimeEvent, ?, ?>> compiled = new HashSet<>();

		final EventAggregateCompiler compiler = new EventAggregateCompiler(schema);
		final EventAggregationOptimizer optimizer = new EventAggregationOptimizer(schema, eventAggregates);
		for (EventAggregate ea : optimizer.getOptimizedAggregates() ) {
			compiled.add(compiler.compile(ea));
		}

		var sorted = new ArrayList<>(compiled);
		sorted.sort(Comparator.comparing(pa -> pa.getAggregateFunction().getId()));
		return new AggregationConfig<>(sorted);
	}

}
