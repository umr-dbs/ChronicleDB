package de.umr.chronicledb.index;

import java.nio.ByteBuffer;
import java.util.function.Function;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;

/**
 * Description for the Value-type of an {@link Index}. The description contains
 * information on the (de-)serialization of entries as well as
 */
public class IndexValueDescription<Key, Value> {

	private final Function<Value, Key>		keyFunc;

	private final FixedSizeSerializer<Key>	keySerializer;

	private final Serializer<Value>			valueSerializer;

	private final Function<ByteBuffer, Key>	keyExtractor;

	/**
	 * Creates a new IndexValueDescription instance
	 * 
	 * @param keyFunc
	 *            The function that extracts the index key from a given value.
	 * @param keySerializer
	 *            The serializer for index keys.
	 * @param valueSerializer
	 *            The value serializer.
	 */
	public IndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer,
		Serializer<Value> valueSerializer) {
		this(keyFunc, keySerializer, valueSerializer, new DefaultKeyExtractor<>(keyFunc, valueSerializer));
	}

	/**
	 * Creates a new IndexValueDescription instance
	 * 
	 * @param keyFunc
	 *            The function that extracts the index key from a given value.
	 * @param keySerializer
	 *            The serializer for index keys.
	 * @param valueSerializer
	 *            The value serializer.
	 * @param keyExtractor
	 *            Extractor that directly reads a key from a serialized value.
	 */
	public IndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer,
		Serializer<Value> valueSerializer, Function<ByteBuffer, Key> keyExtractor) {
		this.keyFunc = keyFunc;
		this.keySerializer = keySerializer;
		this.valueSerializer = valueSerializer;
		this.keyExtractor = keyExtractor;
	}

	/**
	 * @return The function that extracts the index key from a given value.
	 */
	public Function<Value, Key> getKeyFunc() {
		return this.keyFunc;
	}

	/**
	 * @return The serializer for index keys.
	 */
	public FixedSizeSerializer<Key> getKeySerializer() {
		return this.keySerializer;
	}

	/**
	 * @return The value serializer.
	 */
	public Serializer<Value> getValueSerializer() {
		return this.valueSerializer;
	}

	/**
	 * @return Extractor that directly reads a key from a serialized value.
	 */
	public Function<ByteBuffer, Key> getKeyExtractor() {
		return this.keyExtractor;
	}

	/**
	 * Default key extractor implementation that deserializes a value and
	 * applies the Key Function.
	 * 
	 * @param <Key>
	 * @param <Value>
	 */
	public static class DefaultKeyExtractor<Key, Value> implements Function<ByteBuffer, Key> {

		private final Function<Value, Key>	keyFunc;

		private final Serializer<Value>		valueSerializer;

		/**
		 * Creates a new DefaultKeyExtractor instance
		 * 
		 * @param keyFunc
		 *            The function that extracts the index key from a given
		 *            value.
		 * @param valueSerializer
		 *            The value serializer.
		 */
		DefaultKeyExtractor(Function<Value, Key> keyFunc, Serializer<Value> valueSerializer) {
			this.keyFunc = keyFunc;
			this.valueSerializer = valueSerializer;
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public Key apply(ByteBuffer t) {
			final int oldPos = t.position();
			try {
				return keyFunc.apply(valueSerializer.deserialize(t));
			}
			finally {
				t.position(oldPos);
			}
		}

	}
}
