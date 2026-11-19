package de.umr.chronicledb.event.store.config;

import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import lombok.*;

import java.util.Map;

/**
 * Description of a single attribute of an {@link EventSchemaConfigPojo}.
 */
@Data
@NoArgsConstructor
@RequiredArgsConstructor
@AllArgsConstructor
public class AttributeConfigPojo {
	
	public Attribute toAttribute() {
		Attribute result = new Attribute(name, type);
		result.setNullable(nullable);
		for (Map.Entry<String, String> property : properties.entrySet()) {
			result.setProperty(property.getKey(), property.getValue());
		}
		return result;
	}
	
	/** The attribute name */
	@NonNull
	private String name;
	
	/** The attribute data type */
	@NonNull
	private DataType type;
	
	/** Nullable indicator */
	@NonNull
	private boolean nullable;

	/** The attribute's properties */
	private Map<String, String> properties = Map.of();
}
