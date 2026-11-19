package de.umr.chronicledb.event.store.secondaryIndex.impl;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.secondaryIndex.Util;
import de.umr.chronicledb.event.store.secondaryIndex.impl.base.AbstractTABPlusSecondaryIndex;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.UpdatableTABPlusTree;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.Attribute;

import java.io.IOException;
import java.nio.file.Path;

public class TABPlusSecondaryIndex<K extends Comparable<K>> extends AbstractTABPlusSecondaryIndex<K> {

    public static AbstractTABPlusSecondaryIndex<?> create(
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

    public static <Key extends Comparable<Key>> AbstractTABPlusSecondaryIndex<Key> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            FixedSizeSerializer<Key> keySerializer,
            int blockSize,
            int bufferSize,
            ContainerStorageConfig csc) throws IOException {


        TABPlusIndexValueDescription<Key, SecondaryIndexEntry<Key>> desc = new TABPlusIndexValueDescription<>(
                SecondaryIndexEntry::getKey,
                keySerializer,
                new Util.EntrySerializer<>(keySerializer),
                AggregationConfig.emptyConfig()
        );

        TABPlusConfig<Key, SecondaryIndexEntry<Key>> config = new TABPlusConfig<>(
                desc,
                directory,
                name,
                blockFactory,
                blockSize,
                bufferSize,
                0.1f
        );


        UpdatableTABPlusTree<Key, SecondaryIndexEntry<Key>> tree = new UpdatableTABPlusTree<>(config, csc);
        return new TABPlusSecondaryIndex<>(tree, 20_000);
    }

    private TABPlusSecondaryIndex(UpdatableTABPlusTree<K, SecondaryIndexEntry<K>> delegate, int inMemorySize) {
        super(delegate, new TreeMapSecondaryIndex<>(), inMemorySize);
    }
}
