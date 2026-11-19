package de.umr.chronicledb.common.query.aggregation.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;

/**
 * Basic implementation of the {@link Aggregate} interface. Implementors must
 * provide an id string and a valid lift function (cf. {@link Aggregate}).
 * Furthermore they provide implementations of {@link #merge(Object, Object)}
 * and {@link #lower(Object)}.
 */
public abstract class AbstractAggregate<IN, MERGE, OUT> implements Aggregate<IN, MERGE, OUT> {

	/** The system-wide unique id of this aggregate */
	private final String						id;

	/**
	 * Creates a new AbstractAggregate instance
	 * 
	 * @param id
	 *            The system-wide unique id of this aggregate.
	 */
	protected AbstractAggregate(String id) {
		this.id = id;
	}

	/**
	 * {@inheritDoc}
	 */
	public final String getId() {
		return this.id;
	}
}
