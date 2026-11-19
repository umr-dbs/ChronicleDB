package de.umr.chronicledb.index.concurrent.bplus;

import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.base.AbstractBPlusTree;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;

import java.io.IOException;
import java.util.concurrent.locks.ReentrantLock;

public class ConcurrentBPlusTree<Key extends Comparable<Key>, Value> extends AbstractBPlusTree<Key,Value> {

    public ConcurrentBPlusTree(BPlusConfig<Key, Value> config, ConcurrentContainerStorageConfig storageConfig) throws IOException {
        super(config, storageConfig, new ReentrantLock());
    }
}
