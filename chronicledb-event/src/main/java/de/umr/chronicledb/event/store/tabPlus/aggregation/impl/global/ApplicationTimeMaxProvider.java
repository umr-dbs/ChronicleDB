package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import de.umr.chronicledb.common.query.aggregation.impl.AbstractAggregate;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import org.kohsuke.MetaInfServices;

@MetaInfServices
public class ApplicationTimeMaxProvider implements GlobalAggregateProvider {

    public static final String ID = "APPLICATION_TIME_MAX";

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
                new LongMax(getInstanceId()),
                LongSerializer.INSTANCE);
    }

    /**
     * Maximum implementation for application time of type long
     */
    private static final class LongMax extends AbstractAggregate<SystemTimeEvent, Long, Long> {

        /**
         * Creates a new LongMax instance
         * @param id The aggregate function's unique id
         */
        private LongMax(String id) {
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
            return left >= right ? left : right;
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
    public GlobalAggregate newInstance() {
        return new ApplicationTimeMax();
    }
}
