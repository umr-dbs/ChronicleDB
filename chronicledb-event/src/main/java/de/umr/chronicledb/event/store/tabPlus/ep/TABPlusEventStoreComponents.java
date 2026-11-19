package de.umr.chronicledb.event.store.tabPlus.ep;

import de.umr.chronicledb.event.store.AggregatedEventStore;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationOptimizer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.event.schema.EventSchema;
import de.umr.jepc.v2.api.epa.Stream;

import java.util.Optional;

/**
 * This interface provides access to all building blocks of an
 * {@link de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore}.
 */
public interface TABPlusEventStoreComponents {

    /**
     * Checks whether the stored stream matches the given {@link Stream Stream EPA}.
     *
     * @param stream         The stream source.
     * @return <code>true</code> if the stored stream matches the given {@link Stream Stream EPA}, <code>false otherwise</code>
     */
    boolean matchesSource(Stream stream);

    /**
     * @return The event schema
     */
    EventSchema getSchema();

    /**
     * @return The store itself.
     */
    AggregatedEventStore getStore();

    /**
     * @return The primary index
     */
    AbstractTABPlusTree<SystemTimeKey, SystemTimeEvent> getPrimaryIndex();

    /**
     * @return The out-of-order store.
     */
    OutOfOrderStore<SystemTimeKey, SystemTimeEvent> getOutOfOrderStore();

    /**
     * @return The aggregate compiler.
     */
    EventAggregateCompiler getAggregateCompiler();

    /**
     * @return The aggregation optimizer.
     */
    EventAggregationOptimizer getAggregationOptimizer();

    /**
     * If present, retrieves the secondary index for the given attribute.
     *
     * @param attribtue The name of the attribute.
     * @param keyClass  The class of the key type.
     * @param <K>       The key-type of the secondary index.
     * @return The secondary index for the given attribute.
     */
    <K extends Comparable<K>> Optional<SecondaryIndex<K>> getSecondaryIndex(String attribtue, Class<K> keyClass);

    /**
     * @return The primary index configuration
     */
    TABPlusConfig<SystemTimeKey, SystemTimeEvent> getPrimaryIndexConfig();

    /**
     * @return The primary index storage configuration
     */
    ContainerStorageConfig getPrimaryIndexStorageConfig();

}
