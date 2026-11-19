package de.umr.chronicledb.event.store.tabPlus.config;

import de.umr.chronicledb.event.store.config.*;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.List;

/**
 * Configuration of an {@link AbstractTABPlusEventStore}.
 */
@Data
@NoArgsConstructor
public class TABPlusEventStoreConfigPojo {
	
	/** Description of the implementation to use */
	public enum Implementation { CONCURRENT, SINGLE_THREADED }
	
	/** The implementation */
	@NonNull
	private Implementation implementation;
	
	/** The spare space to reserve in leaf nodes */
	private float nodeSpare = 0.1f;
	
	/** The event schema */
	@NonNull
	private EventSchemaConfigPojo schema = null;
	
	/** The lightweight index configuration */
	@NonNull
	private LightweightConfigPojo lightweightConfig = new LightweightConfigPojo();
	
	/** The buffer configuration */
	@NonNull
	private BufferConfigPojo bufferConfig = new BufferConfigPojo();
	
	/** The container configuration */
	@NonNull
	private ContainerConfigPojo containerConfig = new ContainerConfigPojo();
	
	/** The block factory configuration */
	@NonNull
	private BlockFactoryConfigPojo blockFactoryConfig = new BlockFactoryConfigPojo();

	/** The out-of-order configuration */
	@NonNull
	private OutOfOrderConfigPojo outOfOrderConfig = new OutOfOrderConfigPojo();

	/** The secondary index configuration */
	@NonNull
	private List<SecondaryIndexConfigPojo> secondaryIndexConfig = List.of();

	/**
	 * The write-ahead-log series id assigned to this time series when it is
	 * created. It is part of the stream's identity: every WAL record for this
	 * stream is tagged with it, and it stays stable across restarts. {@code -1}
	 * means "not yet assigned" (e.g., a store created before the WAL existed).
	 */
	private long seriesId = -1;

	/**
	 * Full constructor (excluding {@link #seriesId}, which defaults to -1 and is
	 * set separately when the stream is created). Kept explicit so existing
	 * call sites remain source-compatible.
	 */
	public TABPlusEventStoreConfigPojo(Implementation implementation,
									   float nodeSpare,
									   EventSchemaConfigPojo schema,
									   LightweightConfigPojo lightweightConfig,
									   BufferConfigPojo bufferConfig,
									   ContainerConfigPojo containerConfig,
									   BlockFactoryConfigPojo blockFactoryConfig,
									   OutOfOrderConfigPojo outOfOrderConfig,
									   List<SecondaryIndexConfigPojo> secondaryIndexConfig) {
		this.implementation = implementation;
		this.nodeSpare = nodeSpare;
		this.schema = schema;
		this.lightweightConfig = lightweightConfig;
		this.bufferConfig = bufferConfig;
		this.containerConfig = containerConfig;
		this.blockFactoryConfig = blockFactoryConfig;
		this.outOfOrderConfig = outOfOrderConfig;
		this.secondaryIndexConfig = secondaryIndexConfig;
	}
}
