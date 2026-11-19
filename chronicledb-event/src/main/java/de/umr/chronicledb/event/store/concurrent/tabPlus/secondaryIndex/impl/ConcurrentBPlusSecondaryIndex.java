package de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.impl;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.secondaryIndex.Util;
import de.umr.chronicledb.event.store.secondaryIndex.impl.base.AbstractBPlusSecondaryIndex;
import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;
import de.umr.chronicledb.index.concurrent.bplus.ConcurrentBPlusTree;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.Attribute;

import java.io.IOException;
import java.nio.file.Path;

public class ConcurrentBPlusSecondaryIndex<K extends Comparable<K>> extends AbstractBPlusSecondaryIndex<K> implements ConcurrentSecondaryIndex<K> {

    public static <Key extends Comparable<Key>> ConcurrentBPlusSecondaryIndex<Key> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            FixedSizeSerializer<Key> keySerializer,
            int blockSize,
            int bufferSize,
            ConcurrentContainerStorageConfig csc) throws IOException {


        BPlusIndexValueDescription<Key, SecondaryIndexEntry<Key>> desc = new BPlusIndexValueDescription<>(
                SecondaryIndexEntry::getKey,
                keySerializer,
                new Util.EntrySerializer<>(keySerializer)
        );

        BPlusConfig<Key, SecondaryIndexEntry<Key>> config = new BPlusConfig<>(
                desc,
                directory,
                name,
                blockFactory,
                blockSize,
                bufferSize
        );


        ConcurrentBPlusTree<Key, SecondaryIndexEntry<Key>> tree = new ConcurrentBPlusTree<>(config, csc);
        return new ConcurrentBPlusSecondaryIndex<>(tree);
    };

    public static ConcurrentBPlusSecondaryIndex<?> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            Attribute attrib,
            int blockSize,
            int bufferSize,
            ConcurrentContainerStorageConfig csc) throws IOException {

        return create(
                directory,
                name,
                blockFactory,
                (FixedSizeSerializer) Util.getKeySerializer(attrib),
                blockSize,
                bufferSize,
                csc
        );
    }

    private ConcurrentBPlusSecondaryIndex(ConcurrentBPlusTree<K, SecondaryIndexEntry<K>> delegate) {
        super(delegate);
    }
}
