package de.umr.chronicledb.index.tabplus.aggregation;

import java.util.Objects;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

/**
 * Enriches aggregate definitions (cf. {@link Aggregate}) with persistence
 * information. Thus, allowing them to be used as materialized aggregates within
 * a {@link AbstractTABPlusTree}.
 * 
 * @param <IN>
 *            The aggregate input type.
 * @param <MERGE>
 *            The aggregate merge type.
 * @param <OUT>
 *            The aggregate output type.
 */
public final class PersistentAggregate<IN, MERGE, OUT> {

	/** The actual aggregate definition */
	private final Aggregate<IN, MERGE, OUT>		aggregateFunction;

	/** The corresponding serializer */
	private final FixedSizeSerializer<MERGE>	serializer;

	/**
	 * Creates a new PersistentAggregate instance
	 * 
	 * @param aggregateFunction
	 *            The actual aggregate definition.
	 * @param serializer
	 *            The corresponding serializer.
	 */
	public PersistentAggregate(Aggregate<IN, MERGE, OUT> aggregateFunction, FixedSizeSerializer<MERGE> serializer) {
		this.aggregateFunction = aggregateFunction;
		this.serializer = serializer;
	}

	/**
	 * @return The actual aggregate definition.
	 */
	public Aggregate<IN, MERGE, OUT> getAggregateFunction() {
		return this.aggregateFunction;
	}

	/**
	 * @return The corresponding serializer.
	 */
	public FixedSizeSerializer<MERGE> getSerializer() {
		return this.serializer;
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public int hashCode() {
		return Objects.hash(aggregateFunction.getId());
	}

	/**
	 * @{inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( getClass() != obj.getClass() )
			return false;
		PersistentAggregate<?, ?, ?> other = (PersistentAggregate<?, ?, ?>) obj;
		return Objects.equals(aggregateFunction.getId(), other.aggregateFunction.getId());
	}

}
