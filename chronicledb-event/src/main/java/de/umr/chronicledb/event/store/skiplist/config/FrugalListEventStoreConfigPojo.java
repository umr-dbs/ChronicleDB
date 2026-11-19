package de.umr.chronicledb.event.store.skiplist.config;

import de.umr.chronicledb.event.store.config.*;
import de.umr.chronicledb.event.store.skiplist.base.AbstractFrugalListEventStore;
import lombok.*;

import java.util.List;

/**
 * Configuration of an {@link AbstractFrugalListEventStore}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FrugalListEventStoreConfigPojo {


    /** Description of the implementation to use */
    public enum Implementation { SINGLE_THREADED }

    /** The implementation */
    @NonNull
    private Implementation implementation;

    /** The spare space to reserve in leaf nodes */
    private float nodeSpare = 0.1f;

    /** The event schema */
    @NonNull
    private EventSchemaConfigPojo schema = null;

    /** The buffer configuration */
    @NonNull
    private BufferConfigPojo bufferConfig = new BufferConfigPojo();

    /** The container configuration */
    @NonNull
    private ContainerConfigPojo containerConfig = new ContainerConfigPojo();

    /** The block factory configuration */
    @NonNull
    private BlockFactoryConfigPojo blockFactoryConfig = new BlockFactoryConfigPojo();

    /** The secondary index configuration */
    @NonNull
    private List<SecondaryIndexConfigPojo> secondaryIndexConfig = List.of();

}
