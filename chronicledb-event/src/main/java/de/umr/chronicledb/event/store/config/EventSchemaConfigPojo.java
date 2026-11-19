package de.umr.chronicledb.event.store.config;

import de.umr.event.schema.EventSchema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Configures the {@link EventSchema}
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EventSchemaConfigPojo {
	
	/**
	 * @return A schema instance matching this configuration.
	 */
	public EventSchema toSchema() {
		return new EventSchema(this.attributes.stream().map(AttributeConfigPojo::toAttribute).collect(Collectors.toList()));
	}
	
	/** The attributes of this schema */
	@NonNull
	private List<AttributeConfigPojo> attributes = Collections.emptyList();
}
