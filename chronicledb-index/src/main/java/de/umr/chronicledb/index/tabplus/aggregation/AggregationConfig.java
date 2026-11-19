package de.umr.chronicledb.index.tabplus.aggregation;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

/**
 * Configures the aggregates to be materialized within an
 * {@link AbstractTABPlusTree}.
 * 
 * @param <Value>
 *            The type of the aggregate values.
 */
public final class AggregationConfig<Value> {
	/**
	 * @param <Value>
	 * @param <Value>
	 *            The type of the aggregate values.
	 * @return An empty aggregation config, meaning no aggregates will be
	 *         materialized.
	 */
	public static <Value> AggregationConfig<Value> emptyConfig() {
		return new AggregationConfig<>(Collections.emptyList());
	}

	/** The list of aggregates to maintain */
	final List<PersistentAggregate<Value, ?, ?>>	persistentAggregates;

	@SuppressWarnings("rawtypes")
	/** The raw aggregates without persistence information */
	private final Aggregate[]						rawAggregates;

	/**
	 * The bulk aggregator factory
	 */
	private final Supplier<BulkAggregator<Value>>	bulkFactory;

	/** A materialized empty AggregationValues */
	private final AggregationValues<Value>			empty;

	/** The number of bytes to use for null-value information */
	private final int								nullMapBytes;

	/**
	 * The size in bytes of an {@link AggregationValues} instance for this
	 * configuration
	 */
	private final int								serializedSize;

	/**
	 * Creates a new AggregationConfig instance
	 * 
	 * @param aggregates
	 *            The list of aggregates to maintain.
	 */
	public AggregationConfig(List<PersistentAggregate<Value, ?, ?>> aggregates) {
		this.persistentAggregates = aggregates;
		this.nullMapBytes = (aggregates.size() + Byte.SIZE - 1) / Byte.SIZE;
		this.serializedSize = (int) aggregates.stream()
			.collect(Collectors.summarizingInt(agg -> agg.getSerializer().getSerializedSize()))
			.getSum() + nullMapBytes;
		this.rawAggregates = new Aggregate[aggregates.size()];
		
		List<Aggregate<Value,?,?>> aggregateFunctions = new ArrayList<>();
		for (int i = 0; i < rawAggregates.length; i++) {
			this.rawAggregates[i] = aggregates.get(i).getAggregateFunction();
			aggregateFunctions.add(aggregates.get(i).getAggregateFunction());
		}

		this.bulkFactory = BulkAggregator.createFactory(aggregateFunctions);
		this.empty = new AggregationValues<>(this.rawAggregates);
	}

	public List<Aggregate<Value,?,?>> getAggregates() {
		return persistentAggregates.stream().map(PersistentAggregate::getAggregateFunction).collect(Collectors.toList());
	}

	/**
	 * Initializes an {@link AggregationValues} instance for the given value.
	 *
	 * @param value
	 *            The value to initialize materialized aggregates for.
	 * @return An {@link AggregationValues} instance for the given value.
	 */
	public AggregationValues<Value> apply(final Value value) {
		return new AggregationValues<>(rawAggregates,bulkFactory.get().init(value).close());
	}


	/**
	 * Initializes an {@link AggregationValues} instance for the given values.
	 * 
	 * @param valIter
	 *            The values to initialize materialized aggregates for.
	 * @return An {@link AggregationValues} instance for the given values.
	 */
	public AggregationValues<Value> applyAll(final Iterator<Value> valIter) {
		if ( empty.values.length == 0 )
			return empty;
		BulkAggregator<Value> ba = bulkFactory.get();
		if ( valIter.hasNext() ) {
			ba.init(valIter.next());
			while (valIter.hasNext()) {
				ba.update(valIter.next());
			}
		}
		return new AggregationValues<>(rawAggregates, ba.close());
	}

	/**
	 * @return An empty {@link AggregationValues} instance for this
	 *         configuration.
	 */
	public AggregationValues<Value> empty() {
		return empty;
	}

	/**
	 * Checks if the given aggregate is maintained as materialized aggregate.
	 * 
	 * @param <I>
	 *            The aggregate input type.
	 * @param <M>
	 *            The aggregate merge type.
	 * @param <O>
	 *            The aggregate output type.
	 * @param aggregate
	 *            The aggregate function.
	 * @return <code>true</code> if if the given aggregate is maintained as
	 *         materialized aggregate, <code>false</code> otherwise.
	 */
	public <I, M, O> boolean contains(Aggregate<I, M, O> aggregate) {
		for (Aggregate<?, ?, ?> agg : rawAggregates) {
			if ( agg.getId().equals(aggregate.getId()) )
				return true;
		}
		return false;
	}

	/**
	 * @return The number of materialized aggregates for this configuration.
	 */
	public int getAggregateCount() {
		return rawAggregates.length;
	}

	/**
	 * @return The size in bytes of an {@link AggregationValues} instance for
	 *         this configuration
	 */
	public int getSerializedSize() {
		return serializedSize;
	}

	/**
	 * Creates a serializer for {@link AggregationValues} created with this
	 * configuration.
	 * 
	 * @return
	 */
	@SuppressWarnings("rawtypes")
	public FixedSizeSerializer<AggregationValues<Value>> createSerializer() {

		// Collect value serializers
		final FixedSizeSerializer[] srs = persistentAggregates.stream()
			.map(pa -> pa.getSerializer())
			.collect(Collectors.toList()).toArray(new FixedSizeSerializer[0]);

		return new FixedSizeSerializer<AggregationValues<Value>>() {

			/**
			 * @{inheritDoc}
			 */
			@SuppressWarnings("unchecked")
			@Override
			public void serialize(AggregationValues<Value> value, ByteBuffer target) throws BufferOverflowException {
				final int nullMapStart = target.position();

				target.position(target.position() + nullMapBytes);

				byte[] nullmap = new byte[nullMapBytes];

				for (int i = 0; i < srs.length; i++) {
					if ( value.values[i] != null )
						srs[i].serialize(value.values[i], target);
					else {
						int bytePos = i / Byte.SIZE;
						int bitPos = i % Byte.SIZE;
						nullmap[bytePos] |= (byte) (1 << bitPos);
					}
				}

				// Write null map
				for (int i = 0; i < nullMapBytes; i++)
					target.put(nullMapStart + i, nullmap[i]);

				target.position(nullMapStart + serializedSize);
			}

			/**
			 * @{inheritDoc}
			 */
			@Override
			public AggregationValues<Value> deserialize(ByteBuffer src) throws BufferUnderflowException {
				final int start = src.position();
				Object[] values = new Object[srs.length];

				byte[] nullmap = new byte[nullMapBytes];

				for (int i = 0; i < nullMapBytes; i++)
					nullmap[i] = src.get();

				for (int i = 0; i < srs.length; i++) {
					int bytePos = i / Byte.SIZE;
					int bitPos = i % Byte.SIZE;

					// Is null?
					if ( (nullmap[bytePos] & (byte) (1 << bitPos)) == 0 ) {
						values[i] = srs[i].deserialize(src);
					}
				}
				src.position(start + serializedSize);
				return new AggregationValues<>(rawAggregates, values);
			}

			/**
			 * @{inheritDoc}
			 */
			@Override
			public int getSerializedSize() {
				return serializedSize;
			}
		};

	}

}
