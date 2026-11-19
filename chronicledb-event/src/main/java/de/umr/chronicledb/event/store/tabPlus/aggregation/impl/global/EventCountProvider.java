package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import de.umr.chronicledb.common.query.aggregation.impl.AbstractAggregate;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.EventSchema;
import org.kohsuke.MetaInfServices;

/**
 * Provider implementation for the global event count aggregate (see
 * {@link EventCount}).
 */
@MetaInfServices
public class EventCountProvider implements GlobalAggregateProvider {

	public static final String ID = "COUNT";

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String aggregateId() {
		return ID;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public PersistentAggregate<SystemTimeEvent, Long, Long> create(EventSchema schema) {
		return new PersistentAggregate<>(
			new EventCountImpl(getInstanceId()),
			LongSerializer.INSTANCE);
	}
	
	/**
	 * Count implementation for events
	 */
	private static final class EventCountImpl extends AbstractAggregate<SystemTimeEvent, Long, Long> {
		
		/**
		 * Creates a new EventCountImpl instance
		 */
		private EventCountImpl(String id) {
			super(id);
		}
		
		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lift(SystemTimeEvent in) {
			return 1L;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public Long lower(Long in) {
			return in;
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public EventCount newInstance() {
		return new EventCount();
	}
}
