package de.umr.chronicledb.index.tabplus;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.function.Function;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;

/**
 * Extended {@link IndexValueDescription} for the {@link AbstractTABPlusTree}. This
 * description contains the specification of the aggregates to materialize
 * within the tree.
 */
public final class TABPlusIndexValueDescription<Key extends Comparable<Key>, Value>
	extends IndexValueDescription<Key, Value> {

	private final AggregationConfig<Value>						aggregationConfig;

	private final FixedSizeSerializer<IndexEntry<Key, Value>>	indexEntrySerializer;

	/**
	 * Creates a new TABPlusIndexValueDescription instance
	 * 
	 * @param keyFunc
	 *            The function that extracts the index key from a given value.
	 * @param keySerializer
	 *            The serializer for index keys.
	 * @param valueSerializer
	 *            The value serializer.
	 * @param aggregationConfig
	 *            The configuration for materialized aggregates.
	 * @param keyExtractor
	 *            Extractor that directly reads a key from a serialized value.
	 */
	public TABPlusIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer,
		Serializer<Value> valueSerializer, AggregationConfig<Value> aggregationConfig,
		Function<ByteBuffer, Key> keyExtractor) {
		super(keyFunc, keySerializer, valueSerializer, keyExtractor);
		this.aggregationConfig = aggregationConfig;
		this.indexEntrySerializer = createIndexSerializer(keySerializer, aggregationConfig);
	}

	/**
	 * Creates a new TABPlusIndexValueDescription instance
	 * 
	 * @param keyFunc
	 *            The function that extracts the index key from a given value.
	 * @param keySerializer
	 *            The serializer for index keys.
	 * @param valueSerializer
	 *            The value serializer.
	 * @param aggregationConfig
	 *            The configuration for materialized aggregates.
	 */
	public TABPlusIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer,
		Serializer<Value> valueSerializer, AggregationConfig<Value> aggregationConfig) {
		super(keyFunc, keySerializer, valueSerializer);
		this.aggregationConfig = aggregationConfig;
		this.indexEntrySerializer = createIndexSerializer(keySerializer, aggregationConfig);
	}

	/**
	 * @return the aggregationConfig
	 */
	public AggregationConfig<Value> getAggregationConfig() {
		return this.aggregationConfig;
	}

	/**
	 * @return the indexEntrySerializer
	 */
	public FixedSizeSerializer<IndexEntry<Key, Value>> getIndexEntrySerializer() {
		return this.indexEntrySerializer;
	}

	private static <Key extends Comparable<Key>, Value> FixedSizeSerializer<IndexEntry<Key, Value>> createIndexSerializer(
		FixedSizeSerializer<Key> keySerializer, AggregationConfig<Value> aggConfig) {

		return new FixedSizeSerializer<>() {

			final FixedSizeSerializer<AggregationValues<Value>>	aggSerializer	= aggConfig.createSerializer();
			final int											serializedSize	=
				keySerializer.getSerializedSize() + aggSerializer.getSerializedSize() + Long.BYTES;

			@Override
			public void serialize(IndexEntry<Key, Value> value, ByteBuffer target) throws BufferOverflowException {
				keySerializer.serialize(value.getKey(), target);
				target.putLong(value.getChildId());
				aggSerializer.serialize(value.getAggregates(), target);
			}

			@Override
			public IndexEntry<Key, Value> deserialize(ByteBuffer src) throws BufferUnderflowException {
				return new IndexEntry<>(
					keySerializer.deserialize(src),
					src.getLong(),
					aggSerializer.deserialize(src));
			}

			@Override
			public int getSerializedSize() {
				return serializedSize;
			}
		};
	}

}
