package de.umr.chronicledb.event.store.secondaryIndex.impl;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.secondaryIndex.Util;
import de.umr.chronicledb.event.store.secondaryIndex.impl.base.AbstractBPlusSecondaryIndex;
import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;
import de.umr.chronicledb.index.bplus.BPlusTree;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.Attribute;

import java.io.IOException;
import java.nio.file.Path;

public class BPlusSecondaryIndex<K extends Comparable<K>> extends AbstractBPlusSecondaryIndex<K> {

    public static <Key extends Comparable<Key>> BPlusSecondaryIndex<Key> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            FixedSizeSerializer<Key> keySerializer,
            int blockSize,
            int bufferSize,
            ContainerStorageConfig csc) throws IOException {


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


        BPlusTree<Key, SecondaryIndexEntry<Key>> tree = new BPlusTree<>(config, csc);
        return new BPlusSecondaryIndex<>(tree);
    }

    public static BPlusSecondaryIndex<?> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            Attribute attrib,
            int blockSize,
            int bufferSize,
            ContainerStorageConfig csc) throws IOException {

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


    private BPlusSecondaryIndex(BPlusTree<K, SecondaryIndexEntry<K>> delegate) {
        super(delegate);
    }
}
