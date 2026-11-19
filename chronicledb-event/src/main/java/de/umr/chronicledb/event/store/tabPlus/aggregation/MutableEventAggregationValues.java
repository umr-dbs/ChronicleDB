package de.umr.chronicledb.event.store.tabPlus.aggregation;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;

/**
 * A mutable implementation of {@link EventAggregationValues}. This is mainly
 * used during query processing in order to avoid lots of instantiations.
 * <p>
 * This implementation simply allows to change the instance of the wrapped raw
 * aggregates (see {@link #setWrapped(AggregationValues)}).
 */
public class MutableEventAggregationValues extends EventAggregationValues {

	/**
	 * Creates a new MutableEventAggregationValues instance
	 * 
	 * @param optimizer
	 *            The aggregate optimizer
	 * @param compiler
	 *            The aggregate compiler
	 */
	public MutableEventAggregationValues(EventAggregationOptimizer optimizer, EventAggregateCompiler compiler) {
		super(optimizer, compiler, null);
	}

	/**
	 * @param wrapped
	 *            The raw aggregates to be wrapped.
	 */
	public void setWrapped(AggregationValues<SystemTimeEvent> wrapped) {
		this.src = wrapped;
	}

}
