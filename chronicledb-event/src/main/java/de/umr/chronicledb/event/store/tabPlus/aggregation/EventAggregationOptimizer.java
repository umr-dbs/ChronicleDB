package de.umr.chronicledb.event.store.tabPlus.aggregation;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeCount;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.EventCount;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Optimizes a set of event aggregates. Currently the only optimization
 * is to replace all "count" aggregates on non-null attributes with
 * a global event count.
 */
public final class EventAggregationOptimizer {
	
	private final EventSchema schema;
	
	private final Set<EventAggregate> definedAggreagtes;
	
	private final Set<EventAggregate> optimizedAggreagtes;
	
	private final Set<EventAggregate> availableAggreagtes;

	/**
	 * Creates a new EventAggregationOptimizer instance
	 * @param schema The stream's event schema
	 * @param definedAggreagtes The set of explicitly defined aggregates.
	 */
	public EventAggregationOptimizer(EventSchema schema, Set<? extends EventAggregate> definedAggreagtes) {
		this.schema = schema;
		this.definedAggreagtes = new HashSet<>(definedAggreagtes);
		this.optimizedAggreagtes = optimize(definedAggreagtes);
		this.availableAggreagtes = new HashSet<>(optimizedAggreagtes);
		
		if ( this.availableAggreagtes.contains(new EventCount()) ) {
			for ( Attribute a : schema ) {
				if ( !a.isNullable() )
					this.availableAggreagtes.add( new AttributeCount(a.getName()));
			}
		}
	}
	
	/**
	 * @return The originally defined aggregates.
	 */
	public Set<EventAggregate> getDefinedAggregates() {
		return definedAggreagtes;
	}
	
	/**
	 * @return The optimized aggregates.
	 */
	public Set<EventAggregate> getOptimizedAggregates() {
		return optimizedAggreagtes;
	}
	
	/**
	 * @return All queryable materialized aggregates.
	 */
	public Set<EventAggregate> getAvailableAggregates() {
		return availableAggreagtes;
	}

	/**
	 * Optimizes the given set of aggregates.
	 * @param in
	 *            The set to optimize.
	 * @return The optimized aggregate set.
	 */
	public Set<EventAggregate> optimize(Set<? extends EventAggregate> in) {
		Set<EventAggregate> result = new HashSet<>();
		for (EventAggregate agg : in) {
			result.addAll(optimize(agg));
		}
		return result;
	}

	/**
	 * Optimizes the given aggregate.
	 * @param aggregate The aggregate to optimize
	 * @return A set of aggregates that replace the given aggregate
	 */
	public Set<EventAggregate> optimize(EventAggregate aggregate) {
		if ( aggregate instanceof AttributeCount ) {
			AttributeCount ac = (AttributeCount) aggregate;
			Attribute attrib = schema.byName(ac.getAttribute());
			if ( !attrib.isNullable() )
				return Collections.singleton(new EventCount());
		}
		return Collections.singleton(aggregate);
	}
}
