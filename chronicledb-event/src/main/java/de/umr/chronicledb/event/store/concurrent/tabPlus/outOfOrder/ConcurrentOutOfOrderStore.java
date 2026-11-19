package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;

/**
 * Marker interface for concurrent out-of-order stores.
 */
public interface ConcurrentOutOfOrderStore<Key extends Comparable<Key>, Value> extends OutOfOrderStore<Key,Value> {
}
