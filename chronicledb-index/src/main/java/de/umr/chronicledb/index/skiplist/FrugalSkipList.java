package de.umr.chronicledb.index.skiplist;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;

import java.io.IOException;
import java.util.Optional;

public class FrugalSkipList<Key extends Comparable<Key>, Value> extends AbstractFrugalSkipList<Key, Value> {


    public FrugalSkipList(SkipListConfig<Key, Value> config, ContainerStorageConfig storageConfig) throws IOException {
        super(config, storageConfig);
    }

    public FrugalSkipList(SkipListConfig<Key, Value> config, ContainerStorageConfig storageConfig, IndexModificationCallback<Value> callback) throws IOException {
        super(config, storageConfig, callback);
    }

}