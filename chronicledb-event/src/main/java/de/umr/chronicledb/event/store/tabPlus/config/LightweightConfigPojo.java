package de.umr.chronicledb.event.store.tabPlus.config;

import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.GlobalAggregate;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.Collections;
import java.util.List;

/**
 * Configures the lightweight indexing for an {@link AbstractTABPlusEventStore}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LightweightConfigPojo {
	
	/**
	 * @param compiler An aggregate compiler instance for the underlying event schema.
	 * @return An {@link EventAggregationConfig} matching this configuration.
	 */
	public EventAggregationConfig toAggregationConfig(EventAggregateCompiler compiler) {
		EventAggregationConfig result = EventAggregationConfig.create();
		
		for ( String glob : this.aggregates ) {
			result.addAggregate(compiler.globalAggregateById(glob));
		}
		
		for ( LightweightAttributeConfigPojo ac : this.attributeAggregates ) {
			for ( String agg : ac.getAggregates() ) {
				result.addAggregate( compiler.attributeAggregateById(ac.getAttribute(), agg));
			}
		}
		return result;
	}

	/**
	 * The ids of the {@link GlobalAggregate global aggregates} to materialize
	 */
	@NonNull
	private List<String> aggregates = Collections.emptyList();
	
	/**
	 * The lightweight configuration for attributes of the schema.
	 */
	@NonNull
	private List<LightweightAttributeConfigPojo> attributeAggregates = Collections.emptyList();
}
