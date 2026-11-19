package de.umr.chronicledb.common.serialization;

/**
 * Extended serializer for fixed size values.
 */
public interface FixedSizeSerializer<T> extends Serializer<T> {

	/**
	 * @return The size of a serialized value in bytes.
	 */
	int getSerializedSize();

}
