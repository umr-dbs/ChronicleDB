package de.umr.chronicledb.index.tabplus.aggregation;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import de.umr.chronicledb.common.query.aggregation.Aggregate;

/**
 * Summarizes multiple aggregates for the given value type.
 * 
 * @param <Value>
 *            The type from which the aggregates are computed.
 */
@SuppressWarnings("rawtypes")
public final class AggregationValues<Value> {

	private static final Aggregate[] EMPTY_AGGREGATES = new Aggregate[0];

	/**
	 * This class should be used if recurring operations occur on the same set
	 * of aggregate functions. It provides methods for bulk-computing aggregates
	 * as well as creating empty aggregation values or aggregation values for a
	 * single element.
	 * @param <Value>
	 *            The type from which the aggregates are computed.
	 */
	public static class Factory<Value> {

		/** Empty values */
		private final AggregationValues<Value> empty;

		/** The aggregate functions */
		private final Aggregate[] aggregates;

		/** The bulk-loader factory */
		private final Supplier<BulkAggregator<Value>> bulkFactory;

		public Factory(List<Aggregate<Value,?,?>> aggregates) {
			this.aggregates = aggregates.toArray(EMPTY_AGGREGATES);
			this.empty = new AggregationValues<>(this.aggregates, new Object[this.aggregates.length]);
			this.bulkFactory = BulkAggregator.createFactory(aggregates);
		}

		/**
		 * Creates an instance based on the given aggregate functions and values.
		 * @param vIter
		 *            The values to compute the aggregates on.
		 * @return An instance based on the given aggregate functions and values.
		 */
		public AggregationValues<Value> create(Iterator<Value> vIter) {
			BulkAggregator<Value> ba = bulkFactory.get();
			if ( vIter.hasNext() ) {
				ba.init(vIter.next());
				while ( vIter.hasNext() ) {
					ba.update(vIter.next());
				}
			}
			return new AggregationValues<>(aggregates, ba.close());
		}

		/**
		 * Creates an empty instance based on the given aggregate functions and value.
		 * @param v
		 * 			  The value to initialize the aggregates with.
		 * @return An instance based on the given aggregate functions and value.
		 */
		@SuppressWarnings({ "unchecked" })
		public AggregationValues<Value> create(Value v) {
			AggregationValues<Value> result = new AggregationValues<>(this.aggregates, new Object[this.aggregates.length]);
			for ( int i = 0; i < result.aggregates.length; i++ ) {
				result.values[i] = result.aggregates[i].lift(v);
			}
			return result;
		}

		/**
		 * Creates an empty instance
		 * @return An instance based on the given aggregate functions and values.
		 */
		public AggregationValues<Value> empty() {
			return empty;
		}
	}


	/**
	 * Creates an instance based on the given aggregate functions and values.
	 * 
	 * @param <Value>
	 *     The type from which the aggregates are computed.
	 * @param aggregates
	 *            The aggregates that are stored within the given values
	 * @param vIter
	 *            The values to compute the aggregates on.
	 * @return An instance based on the given aggregate functions and values.
	 */
	public static <Value> AggregationValues<Value> create(List<Aggregate<Value, ?, ?>> aggregates, Iterator<Value> vIter) {
		BulkAggregator<Value> ba = BulkAggregator.create(aggregates);
		if ( vIter.hasNext() ) {
			ba.init(vIter.next());
			while ( vIter.hasNext() ) {
				ba.update(vIter.next());
			}
		}
		return new AggregationValues<>(aggregates.toArray(EMPTY_AGGREGATES), ba.close());
	}

	/**
	 * Creates an empty instance based on the given aggregate functions and value.
	 *
	 * @param <Value>
	 *     The type from which the aggregates are computed.
	 * @param aggregates
	 *            The aggregates that are stored within the given values
	 * @param v
	 * 			  The value to initialize the aggregates with.
	 * @return An instance based on the given aggregate functions and value.
	 */
	@SuppressWarnings({ "unchecked" })
	public static <Value> AggregationValues<Value> create(List<Aggregate<Value, ?, ?>> aggregates, Value v) {
		AggregationValues<Value> result = empty(aggregates);
		for ( int i = 0; i < result.aggregates.length; i++ ) {
			result.values[i] = result.aggregates[i].lift(v);
		}
		return result;
	}

	/**
	 * Creates an empty instance based on the given aggregate functions.
	 *
	 * @param <Value>
	 *     The type from which the aggregates are computed.
	 * @param aggregates
	 *            The aggregates that are stored within the given values
	 * @return An instance based on the given aggregate functions.
	 */
	public static <Value> AggregationValues<Value> empty(List<Aggregate<Value, ?, ?>> aggregates) {
		return new AggregationValues<>(aggregates.toArray(EMPTY_AGGREGATES), new Object[aggregates.size()]);
	}


	/** The definition of the aggregates stored within this instance */
	private final Aggregate[]	aggregates;

	/** The actual aggregation values */
	final Object[]			values;

	/**
	 * Creates a new AggregationValues instance
	 * 
	 * @param aggregates
	 *            The definition of the aggregates stored within this instance.
	 * @param values
	 *            The actual aggregation values.
	 */
	public AggregationValues(Aggregate[] aggregates, Object[] values) {
		assert aggregates.length == values.length;
		this.aggregates = aggregates;
		this.values = values;
	}

	/**
	 * Creates a new empty AggregationValues instance
	 * 
	 * @param aggregates
	 *            The definition of the aggregates stored within this instance.
	 */
	AggregationValues(Aggregate[] aggregates) {
		this.aggregates = aggregates;
		this.values = new Object[aggregates.length];
	}

	/**
	 * Merges this instance with the given one, by applying the
	 * {@link Aggregate#merge(Object, Object)} function of the corresponding
	 * aggregates.
	 * 
	 * @param other
	 *            The instance to merge with.
	 * @return A new instance holding the merged aggregate values.
	 */
	@SuppressWarnings({ "unchecked" })
	public AggregationValues<Value> merge(AggregationValues<Value> other) {
		if ( values.length == 0 )
			return this;

		Object[] out = new Object[values.length];
		for (int i = 0; i < values.length; i++) {
			if ( values[i] == null )
				out[i] = other.values[i];
			else if ( other.values[i] == null )
				out[i] = values[i];
			else
				out[i] = aggregates[i].merge(values[i], other.values[i]);
		}
		return new AggregationValues<>(aggregates, out);
	}

	/**
	 * Retrieves the value of the given aggregate function.
	 * 
	 * @param <M>
	 *            The merge type of the given aggregate function.
	 * @param <O>
	 *            The output type of the given aggregate function.
	 * @param agg
	 *            The definition of the aggregate to retrieve.
	 * @return The value of the given aggregate, or {@link Optional#empty()} if
	 *         not applicable (i.e., due to null values).
	 * @throws IllegalArgumentException
	 *             If the given aggregate definition is not contained within
	 *             this instance.
	 */
	@SuppressWarnings("unchecked")
	public <M, O> Optional<O> getAggregationValue(Aggregate<Value, M, O> agg) throws IllegalArgumentException {
		for (int i = 0; i < values.length; i++) {
			if ( aggregates[i].getId().equals(agg.getId()) )
				return Optional.ofNullable((M)values[i]).map(agg::lower);
		}
		throw new IllegalArgumentException(String.format("No aggregate with id \"%s\"", agg.getId()));
	}
	
	/**
	 * Extracts the requested aggregate values.
	 * @param requested The requested aggregate values.
	 * @return The requested aggregate values.
	 */
	public AggregationValues<Value> extract(List<Aggregate<Value, ?, ?>> requested) {
		Object[] values = new Object[requested.size()];
		int i = 0;
		for ( Aggregate<Value, ?, ?> a : requested ) {
			values[i++] = getAggregationValue(a).orElse(null);
		}
		return new AggregationValues<>(requested.toArray(new Aggregate[values.length]), values);
	}

	/**
	 * Maps the contained aggregate definitions to their corresponding ids. This
	 * is used to provide sound {@link #equals(Object)} and {@link #hashCode()}
	 * implementation.
	 * 
	 * @return The ids of the contained aggregate definitions (cf.
	 *         {@link Aggregate#getId()}).
	 */
	private String[] mapAggregates() {
		String[] aIds = new String[aggregates.length];
		for (int i = 0; i < aIds.length; i++) {
			aIds[i] = aggregates[i].getId();
		}
		return aIds;
	}
	
	

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		if (aggregates.length == 0)
			return "{}";
		
		StringBuilder sb = new StringBuilder();
		sb.append("{ ");
		for ( int i = 0; i < aggregates.length; i++ ) {
			sb.append(aggregates[i].getId())
				.append(" = ")
				.append(Optional.ofNullable(values[i]))
				.append("; ");
		}
		sb.delete(sb.length()-2, sb.length());
		sb.append(" }");
		return sb.toString();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + Arrays.hashCode(mapAggregates());
		result = prime * result + Arrays.hashCode(this.values);
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( getClass() != obj.getClass() )
			return false;
		AggregationValues other = (AggregationValues) obj;
		if ( !Arrays.equals(values, other.values) )
			return false;
		return Arrays.equals(mapAggregates(), other.mapAggregates());
	}

}
