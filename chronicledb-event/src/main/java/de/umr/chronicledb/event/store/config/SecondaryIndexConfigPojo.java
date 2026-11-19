package de.umr.chronicledb.event.store.config;

import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.impl.ConcurrentBPlusSecondaryIndex;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.impl.ConcurrentTABPlusSecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.impl.BPlusSecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.impl.TABPlusSecondaryIndex;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.EventSchema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.io.IOException;
import java.nio.file.Path;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SecondaryIndexConfigPojo {

    public SecondaryIndex<?> toSecondaryIndex(Path directory, String namePrefix, EventSchema schema, BlockFactory blockFactory) throws IOException {
        var attrib = schema.byName(attribute);
        String name = namePrefix + "_SI_" + attrib.getName();

        var csc = ContainerStorageConfig.create(
                containerConfig.toContainerFactory(),
                bufferConfig.toBufferFactory());

        switch ( type ) {
            case BPLUS:
                return BPlusSecondaryIndex.create(directory, name, blockFactory, attrib, containerConfig.getBlockSize(), bufferConfig.getCapacity(), csc);
            case TABPLUS:
                return TABPlusSecondaryIndex.create(directory, name, blockFactory, attrib, containerConfig.getBlockSize(), bufferConfig.getCapacity(), csc);
            default:
                throw new IllegalArgumentException("Unknown/unsupported secondary index type: " + type);
        }
    }

    public ConcurrentSecondaryIndex<?> toConcurrentSecondaryIndex(Path directory, String namePrefix, EventSchema schema, BlockFactory blockFactory) throws IOException {
        var attrib = schema.byName(attribute);
        String name = namePrefix + "_SI_" + attrib.getName();

        var csc = ConcurrentContainerStorageConfig.create(
                containerConfig.toConcurrentContainerFactory(),
                bufferConfig.toConcurrentBufferFactory());

        switch ( type ) {
            case BPLUS:
                return ConcurrentBPlusSecondaryIndex.create(directory, name, blockFactory, attrib, containerConfig.getBlockSize(), bufferConfig.getCapacity(), csc);
            case TABPLUS:
                return ConcurrentTABPlusSecondaryIndex.create(directory, name, blockFactory, attrib, containerConfig.getBlockSize(), bufferConfig.getCapacity(), csc);
            default:
                throw new IllegalArgumentException("Unknown/unsupported concurrent secondary index type: " + type);
        }
    }


    public enum Type { BPLUS, ZBPLUS, TABPLUS, BPLUS_LSM, ZBPLUS_LSM }

    @NonNull
    private String attribute;

    private Type type = Type.BPLUS;

    private ContainerConfigPojo containerConfig = new ContainerConfigPojo();

    private BufferConfigPojo bufferConfig = new BufferConfigPojo();

}
