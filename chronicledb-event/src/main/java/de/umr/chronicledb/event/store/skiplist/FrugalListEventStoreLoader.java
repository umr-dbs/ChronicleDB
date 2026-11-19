package de.umr.chronicledb.event.store.skiplist;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.skiplist.base.AbstractFrugalListEventStore;
import de.umr.chronicledb.event.store.skiplist.config.FrugalListEventStoreConfigPojo;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;


import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.skiplist.FrugalSkipList;
import de.umr.chronicledb.index.skiplist.SkipListIndexValueDescription;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;

/**
 * Helper to create/load an {@link AbstractFrugalListEventStore} based on a
 * POJO-style configuration. See {@link FrugalListEventStoreConfigPojo} for details on
 * how to configure the list.
 */
public final class FrugalListEventStoreLoader {

    public static final String CONFIG_FILE_SUFFIX = "cfg";

    /**
     * Creates a new FrugalListEventStoreLoader instance
     */
    private FrugalListEventStoreLoader() {
    }


    /**
     * Creates a new {@link AbstractFrugalListEventStore} based on the given
     * configuration. The configuration is persisted in the given directory and
     * the list can be re-opened via the {@link #load(Path, String, String, SystemTimeSequenceProvider)} method
     * later on. This method fails, if there already exists an index for the
     * given name and directory.
     *
     * @param directory  The storage directory of the index.
     * @param name       The name of the stream.
     * @param configPojo The index configuration.
     * @return The newly created index.
     * @throws IOException On any I/O error.
     */
    public static AbstractFrugalListEventStore create(Path directory, String name, String streamName, FrugalListEventStoreConfigPojo configPojo, SystemTimeSequenceProvider systemtimeSequenceProvider)
            throws IOException {
        //name is always the defined constant
        AbstractFrugalSkipList.checkName(streamName);

        // Write configuration
        Files.createDirectories(directory);
        Path configFile = directory.resolve(name + "." + CONFIG_FILE_SUFFIX);
        try (BufferedWriter w =
                     Files.newBufferedWriter(configFile, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            ObjectMapper objectMapper = new ObjectMapper();
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(w, configPojo);
        }

        try {
            return createInstance(directory, name, streamName, configPojo, systemtimeSequenceProvider);
        } catch (IOException | IllegalStateException e) {
            Files.delete(configFile);
            throw e;
        }
    }

    /**
     * Loads the {@link AbstractFrugalListEventStore} with the given name from the
     * given directory. The configuration is read from the directory, and
     * afterwards the list is created. This method will fail, if there is no
     * configuration file for the index.
     *
     * @param directory The storage directory of the index.
     * @param name      The name of the stream.
     * @return The newly created index.
     * @throws IOException On any I/O error.
     */
    public static AbstractFrugalListEventStore load(Path directory, String name, String streamName, SystemTimeSequenceProvider systemtimeSequenceProvider) throws IOException {

        //need to only create head index and stack when an existing skipList is being shared

        Path configFile = directory.resolve(name + "." + CONFIG_FILE_SUFFIX);
        FrugalListEventStoreConfigPojo configPojo;
        try (BufferedReader r = Files.newBufferedReader(configFile)) {
            ObjectMapper objectMapper = new ObjectMapper();
            configPojo = objectMapper.readerFor(FrugalListEventStoreConfigPojo.class).readValue(r);
        }
        return createInstance(directory, name, streamName, configPojo, systemtimeSequenceProvider);
    }

    /**
     * Loads the {@link AbstractFrugalListEventStore} with the given name from the
     * given directory. The configuration is read from the directory, and
     * afterwards the list is created. This method will fail, if there is no
     * configuration file for the index.
     *
     * @param eventStore The storage directory of the index.
     * @param name      The name of the stream.
     * @return The newly created index.
     * @throws IOException On any I/O error.
     */
    public void initialize(String name, AbstractFrugalListEventStore eventStore) throws IOException {

        //need to only create head index and stack when an existing skipList is being shared
        eventStore.initialize(name);
    }

    /**
     * Instantiates an {@link AbstractFrugalListEventStore} for the given
     * configuration. If the index already exists, it is loaded. Otherwise a new
     * index is created for the given configuration.
     *
     * @param directory  The storage directory of the index.
     * @param name       The name of the stream.
     * @param configPojo The index configuration.
     * @return The loaded/created index.
     * @throws IOException On any I/O error.
     */
    private static AbstractFrugalListEventStore createInstance(Path directory, String name, String streamName, FrugalListEventStoreConfigPojo configPojo, SystemTimeSequenceProvider systemtimeSequenceProvider)
            throws IOException {

        // Common stuff
        EventSchema schema = configPojo.getSchema().toSchema();
        BlockFactory blockFactory = configPojo.getBlockFactoryConfig().toBlockFactory();

        // Create SkipListConfig

        SkipListConfig<SystemTimeKey, SystemTimeEvent> cfg = new SkipListConfig<>(
                new SkipListIndexValueDescription<>(
                        SystemTimeKey::new,
                        SystemTimeKeySerializer.INSTANCE,
                        SystemTimeEventSerializer.create(schema),
                        SystemTimeEventSerializer::extractKey),

                directory,
                name,
                blockFactory,
                configPojo.getContainerConfig().getBlockSize(),
                configPojo.getBufferConfig().getCapacity(),
                configPojo.getNodeSpare()
        );


        switch (configPojo.getImplementation()) {
            case SINGLE_THREADED: {
                var csc = ContainerStorageConfig.create(
                        configPojo.getContainerConfig().toContainerFactory(),
                        configPojo.getBufferConfig().toBufferFactory());


                // Secondary indexes
                var secondaryIndexes = createSecondaryIndexes(
                        directory,
                        name,
                        schema,
                        blockFactory,
                        configPojo);

                AbstractFrugalListEventStore es =  new FrugalListEventStore(
                        name,
                        new AbstractFrugalListEventStore.SkipListFactory<>() {
                            @Override
                            public FrugalSkipList<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
                                return new FrugalSkipList<>(cfg, csc, callback);
                            }

                            @Override
                            public SkipListConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
                                return cfg;
                            }

                            @Override
                            public ContainerStorageConfig getStorageConfig() {
                                return csc;
                            }
                        },
                        secondaryIndexes,
                        schema,
                        systemtimeSequenceProvider);

                es.initialize(streamName);
                return es;
            }
            default:
                throw new IllegalArgumentException("Unknown Implementation: " + configPojo.getImplementation());
        }
    }

    private static Map<Attribute, SecondaryIndex<?>> createSecondaryIndexes(Path directory, String primaryName, EventSchema schema, BlockFactory blockFactory, FrugalListEventStoreConfigPojo config) throws IOException {
        Map<Attribute, SecondaryIndex<?>> result = new HashMap<>();

        for (var sc : config.getSecondaryIndexConfig()) {
            Attribute attrib = schema.byName(sc.getAttribute());
            result.put(attrib, sc.toSecondaryIndex(directory, primaryName, schema, blockFactory));
        }
        return result;
    }
}
