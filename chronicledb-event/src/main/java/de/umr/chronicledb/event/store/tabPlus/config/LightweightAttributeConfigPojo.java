package de.umr.chronicledb.event.store.tabPlus.config;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.Collections;
import java.util.List;

/**
 * Configures the lighweight indexing for a single attribute.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LightweightAttributeConfigPojo {
	
	/** The name of the attribute */
	@NonNull
	private String attribute;
	
	/** The ids of the aggregates to create */
	@NonNull
	private List<String> aggregates = Collections.emptyList();
}