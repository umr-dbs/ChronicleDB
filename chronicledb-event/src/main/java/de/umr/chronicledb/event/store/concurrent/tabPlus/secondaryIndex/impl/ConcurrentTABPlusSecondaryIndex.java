package de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.impl;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.event.store.secondaryIndex.Util;
import de.umr.chronicledb.event.store.secondaryIndex.impl.base.AbstractTABPlusSecondaryIndex;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.concurrent.tabplus.ConcurrentUpdatableTABPlusTree;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.base.AbstractUpdatableTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.Attribute;

import java.io.IOException;
import java.nio.file.Path;

public class ConcurrentTABPlusSecondaryIndex<Key extends Comparable<Key>> extends AbstractTABPlusSecondaryIndex<Key> implements ConcurrentSecondaryIndex<Key> {
    public static ConcurrentTABPlusSecondaryIndex<?> create(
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

    public static <Key extends Comparable<Key>> ConcurrentTABPlusSecondaryIndex<Key> create(
            Path directory,
            String name,
            BlockFactory blockFactory,
            FixedSizeSerializer<Key> keySerializer,
            int blockSize,
            int bufferSize,
            ConcurrentContainerStorageConfig csc) throws IOException {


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


        ConcurrentUpdatableTABPlusTree<Key, SecondaryIndexEntry<Key>> tree = new ConcurrentUpdatableTABPlusTree<>(config, csc);
        return new ConcurrentTABPlusSecondaryIndex<>(tree, 20_000);
    }

    @Override
    public synchronized void close() throws IOException {
        super.close();
    }

    private ConcurrentTABPlusSecondaryIndex(AbstractUpdatableTABPlusTree<Key, SecondaryIndexEntry<Key>> delegate, int inMemorySize) {
        super(delegate, new ConcurrentTreeMapSecondaryIndex<>(), inMemorySize);
    }
}
