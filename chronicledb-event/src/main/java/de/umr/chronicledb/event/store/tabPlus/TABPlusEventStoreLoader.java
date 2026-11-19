package de.umr.chronicledb.event.store.tabPlus;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.concurrent.tabPlus.ConcurrentTABPlusEventStore;
import de.umr.chronicledb.event.store.concurrent.tabPlus.secondaryIndex.ConcurrentSecondaryIndex;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.wal.WriteAheadLog;
import de.umr.chronicledb.event.store.tabPlus.config.TABPlusEventStoreConfigPojo;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.concurrent.tabplus.ConcurrentTABPlusTree;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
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
 * Helper to create/load an {@link AbstractTABPlusEventStore} based on a
 * POJO-style configuration. See {@link TABPlusEventStoreConfigPojo} for details on
 * how to configure the tree.
 */
public final class TABPlusEventStoreLoader {

	public static final String CONFIG_FILE_SUFFIX = "cfg";

	/**
	 * Sub-directory (relative to the store directory) that holds the WAL segment
	 * files.
	 */
	public static final String WAL_DIR = "wal";

	/**
	 * Global toggle for a <em>per-store</em> write-ahead log. Default {@code false}:
	 * durability is provided by a single engine-wide WAL owned by the caller
	 * (e.g., {@code ChronicleEngine}), so individual stores do not each keep their
	 * own log. Set to {@code true} to make every store created/loaded via this
	 * loader attach and recover its own WAL instead (useful for standalone store
	 * use or benchmarks). The store-level recovery hooks
	 * ({@link AbstractTABPlusEventStore#recoverInsert}, {@code getMaxSystemTime})
	 * remain available regardless of this flag.
	 */
	public static boolean walEnabled = false;

	/**
	 * Creates a new EventTABPlusLoader instance
	 */
	private TABPlusEventStoreLoader() {
	}

	/**
	 * Creates a new {@link AbstractTABPlusEventStore} based on the given
	 * configuration. The configuration is persisted in the given directory and
	 * the tree can be re-opened via the {@link #load(Path, String, SystemTimeSequenceProvider)} method
	 * later on. This method fails, if there already exists an index for the
	 * given name and directory.
	 * 
	 * @param directory
	 *            The storage directory of the index.
	 * @param name
	 *            The name of the stream.
	 * @param configPojo
	 *            The index configuration.
	 * @return The newly created index.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public static AbstractTABPlusEventStore create(Path directory, String name, TABPlusEventStoreConfigPojo configPojo, SystemTimeSequenceProvider systemtimeSequenceProvider)
		throws IOException {
		AbstractTABPlusTree.checkName(name);

		// Write configuration
		Files.createDirectories(directory);
		Path configFile = directory.resolve(name + "." + CONFIG_FILE_SUFFIX);
		try (BufferedWriter w =
			Files.newBufferedWriter(configFile, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
			ObjectMapper objectMapper = new ObjectMapper();
			objectMapper.writerWithDefaultPrettyPrinter().writeValue(w, configPojo);
		}

		try {
			return createInstance(directory, name, configPojo, systemtimeSequenceProvider);
		}
		catch (IOException | IllegalStateException e) {
			Files.delete(configFile);
			throw e;
		}
	}

	/**
	 * Loads the {@link AbstractTABPlusEventStore} with the given name from the
	 * given directory. The configuration is read from the directory, and
	 * afterwards the tree is created. This method will fail, if there is no
	 * configuration file for the index.
	 * 
	 * @param directory
	 *            The storage directory of the index.
	 * @param name
	 *            The name of the stream.
	 * @return The newly created index.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public static AbstractTABPlusEventStore load(Path directory, String name, SystemTimeSequenceProvider systemtimeSequenceProvider) throws IOException {
		Path configFile = directory.resolve(name + "." + CONFIG_FILE_SUFFIX);
		TABPlusEventStoreConfigPojo configPojo;
		try (BufferedReader r = Files.newBufferedReader(configFile)) {
			ObjectMapper objectMapper = new ObjectMapper();
			configPojo = objectMapper.readerFor(TABPlusEventStoreConfigPojo.class).readValue(r);
		}
		return createInstance(directory, name, configPojo, systemtimeSequenceProvider);
	}

	/**
	 * Persists a WAL series id into an existing store's configuration file
	 * ({@code <name>.cfg}). Used to assign an id to a legacy store that was
	 * created before series ids existed, so the id stays stable across restarts.
	 *
	 * @param directory The store directory.
	 * @param name      The stream name.
	 * @param seriesId  The series id to persist.
	 * @throws IOException On any I/O error.
	 */
	public static void persistSeriesId(Path directory, String name, long seriesId) throws IOException {
		Path configFile = directory.resolve(name + "." + CONFIG_FILE_SUFFIX);
		ObjectMapper objectMapper = new ObjectMapper();
		TABPlusEventStoreConfigPojo configPojo;
		try (BufferedReader r = Files.newBufferedReader(configFile)) {
			configPojo = objectMapper.readerFor(TABPlusEventStoreConfigPojo.class).readValue(r);
		}
		configPojo.setSeriesId(seriesId);
		try (BufferedWriter w =
			Files.newBufferedWriter(configFile, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
			objectMapper.writerWithDefaultPrettyPrinter().writeValue(w, configPojo);
		}
	}

	/**
	 * Instantiates an {@link AbstractTABPlusEventStore} for the given
	 * configuration. If the index already exists, it is loaded. Otherwise a new
	 * index is created for the given configuration.
	 * 
	 * @param directory
	 *            The storage directory of the index.
	 * @param name
	 *            The name of the stream.
	 * @param configPojo
	 *            The index configuration.
	 * @return The loaded/created index.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private static AbstractTABPlusEventStore createInstance(Path directory, String name, TABPlusEventStoreConfigPojo configPojo, SystemTimeSequenceProvider systemtimeSequenceProvider)
		throws IOException {

		// Common stuff
		EventSchema schema = configPojo.getSchema().toSchema();
		BlockFactory blockFactory = configPojo.getBlockFactoryConfig().toBlockFactory();

		// Create TABPlusConfig
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);
		EventAggregationConfig aggregationConfig = configPojo.getLightweightConfig().toAggregationConfig(compiler);


		TABPlusConfig<SystemTimeKey, SystemTimeEvent> tabCfg = new TABPlusConfig<>(
			new TABPlusIndexValueDescription<>(
				SystemTimeKey::new,
				SystemTimeKeySerializer.INSTANCE,
				SystemTimeEventSerializer.create(schema),
				aggregationConfig.createAggregationConfig(schema),
				SystemTimeEventSerializer::extractKey),

			directory,
			name,
			blockFactory,
			configPojo.getContainerConfig().getBlockSize(),
			configPojo.getBufferConfig().getCapacity(),
			configPojo.getNodeSpare()
		);


		switch (configPojo.getImplementation()) {
			case CONCURRENT: {
				var csc = ConcurrentContainerStorageConfig.create(
						configPojo.getContainerConfig().toConcurrentContainerFactory(),
						configPojo.getBufferConfig().toConcurrentBufferFactory());

				// Out-of-order
				var oooStore = configPojo.getOutOfOrderConfig().toConcurrentOutOfOrderStoreFactory().create(
						directory,
						name,
						tabCfg.getValueDescription()
				);

				// Secondary indexes
				var secondaryIndexes = createConcurrentSecondaryIndexes(
						directory,
						name,
						schema,
						blockFactory,
						configPojo);

				ConcurrentTABPlusEventStore concurrentStore = new ConcurrentTABPlusEventStore(
						name,
						new AbstractTABPlusEventStore.TABFactory<>() {
							@Override
							public ConcurrentTABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
								return new ConcurrentTABPlusTree<>(tabCfg, csc, callback);
							}

							@Override
							public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
								return tabCfg;
							}

							@Override
							public ContainerStorageConfig getStorageConfig() {
								return csc;
							}
						},
						secondaryIndexes,
						oooStore,
						schema,
						aggregationConfig,
						systemtimeSequenceProvider
						);
				concurrentStore.setSeriesId(configPojo.getSeriesId());
				setupWal(concurrentStore, directory, name, schema, systemtimeSequenceProvider);
				return concurrentStore;
			}
			case SINGLE_THREADED: {
				var csc = ContainerStorageConfig.create(
						configPojo.getContainerConfig().toContainerFactory(),
						configPojo.getBufferConfig().toBufferFactory());

				// Out-of-order
				var oooStore = configPojo.getOutOfOrderConfig().toOutOfOrderStoreFactory().create(
						directory,
						name,
						tabCfg.getValueDescription()
				);

				// Secondary indexes
				var secondaryIndexes = createSecondaryIndexes(
						directory,
						name,
						schema,
						blockFactory,
						configPojo);

				TABPlusEventStore singleThreadedStore = new TABPlusEventStore(
						name,
						new AbstractTABPlusEventStore.TABFactory<>() {
							@Override
							public TABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
								return new TABPlusTree<>(tabCfg, csc, callback);
							}

							@Override
							public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
								return tabCfg;
							}

							@Override
							public ContainerStorageConfig getStorageConfig() {
								return csc;
							}
						},
						secondaryIndexes,
						oooStore,
						schema,
						aggregationConfig,
						systemtimeSequenceProvider);
				singleThreadedStore.setSeriesId(configPojo.getSeriesId());
				setupWal(singleThreadedStore, directory, name, schema, systemtimeSequenceProvider);
				return singleThreadedStore;
			}
			default:
				throw new IllegalArgumentException("Unknown Implementation: " + configPojo.getImplementation());
		}
	}

	/**
	 * Builds a write-ahead log for the given store, replays any records left
	 * behind by a previous crash (skipping events already persisted), restores
	 * the global system-time sequence, and attaches the WAL to the store so
	 * subsequent inserts are logged.
	 *
	 * <p>Replay is idempotent: it only re-applies records whose system time is
	 * greater than the highest system time already durable in the store, so a
	 * repeated crash/restart cannot duplicate events.
	 */
	private static void setupWal(AbstractTABPlusEventStore store,
								 Path directory,
								 String name,
								 EventSchema schema,
								 SystemTimeSequenceProvider sequenceProvider) throws IOException {
		if (!walEnabled)
			return;

		WriteAheadLog wal = WriteAheadLog.forSchema(directory.resolve(WAL_DIR), name, schema);

		final long durableMax = store.getMaxSystemTime();
		final long[] maxSeen = { durableMax };
		wal.replay((timeSeriesId, event) -> {
			final long systemTime = event.getSystemTime();
			if (systemTime > maxSeen[0])
				maxSeen[0] = systemTime;
			if (systemTime > durableMax)
				store.recoverInsert(event);
		});

		// Advance the global system-time sequence past everything recovered so
		// that new inserts receive strictly higher system times.
		sequenceProvider.loadSystemTimeSequence(Math.max(sequenceProvider.getLastSystemTimeSequence(), maxSeen[0]));

		store.attachWal(wal);
	}

	private static Map<Attribute, SecondaryIndex<?>> createSecondaryIndexes(Path directory, String primaryName, EventSchema schema, BlockFactory blockFactory, TABPlusEventStoreConfigPojo config) throws IOException {
		Map<Attribute,SecondaryIndex<?>> result = new HashMap<>();

		for ( var sc : config.getSecondaryIndexConfig() ) {
			Attribute attrib = schema.byName(sc.getAttribute());
			result.put(attrib, sc.toSecondaryIndex(directory,primaryName,schema,blockFactory));
		}
		return result;
	}

	private static Map<Attribute, ConcurrentSecondaryIndex<?>> createConcurrentSecondaryIndexes(Path directory, String primaryName, EventSchema schema, BlockFactory blockFactory, TABPlusEventStoreConfigPojo config) throws IOException {
		Map<Attribute,ConcurrentSecondaryIndex<?>> result = new HashMap<>();

		for ( var sc : config.getSecondaryIndexConfig() ) {
			Attribute attrib = schema.byName(sc.getAttribute());
			result.put(attrib, sc.toConcurrentSecondaryIndex(directory,primaryName,schema,blockFactory));
		}
		return result;
	}
}
