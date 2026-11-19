package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import de.umr.chronicledb.common.query.aggregation.impl.AbstractAggregate;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import org.kohsuke.MetaInfServices;

@MetaInfServices
public class ApplicationTimeMinProvider implements GlobalAggregateProvider {

    public static final String ID = "APPLICATION_TIME_MIN";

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
                new LongMin(getInstanceId()),
                LongSerializer.INSTANCE);
    }

    /**
     * Minimum implementation for application time of type long
     */
    private static final class LongMin extends AbstractAggregate<SystemTimeEvent, Long, Long> {

        /**
         * Creates a new LongMin instance
         * @param id The aggregate function's unique id
         */
        private LongMin(String id) {
            super(id);
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public Long lift(SystemTimeEvent in) {
            return in.getT1();
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public Long merge(Long left, Long right) {
            return left <= right ? left : right;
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
    public ApplicationTimeMin newInstance() {
        return new ApplicationTimeMin();
    }
}
