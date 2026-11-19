package de.umr.chronicledb.event.store.concurrent.tabPlus.outOfOrder;

import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStoreFactory;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;

import java.io.IOException;
import java.nio.file.Path;

public interface ConcurrentOutOfOrderStoreFactory extends OutOfOrderStoreFactory {
    @Override
    <Key extends Comparable<Key>, Value> ConcurrentOutOfOrderStore<Key, Value> create(Path directory, String name, TABPlusIndexValueDescription<Key, Value> description) throws IOException;
}
