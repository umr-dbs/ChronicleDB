package de.umr.chronicledb.event.store.config;

import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainerFactory;
import de.umr.chronicledb.io.concurrent.container.decorators.ConcurrentAsyncWritingContainer;
import de.umr.chronicledb.io.concurrent.container.decorators.ConcurrentLZ4CompressionContainer;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingMacroBlockContainer;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.container.decorators.AsyncWritingContainer;
import de.umr.chronicledb.io.container.decorators.LZ4CompressionContainer;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;
import de.umr.chronicledb.io.container.impl.MacroBlockContainer;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/**
 * Configures the underlying {@link Container}
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContainerConfigPojo {

	public ContainerFactory toContainerFactory() {
		switch (type) {
			case BLOCK_FILE:
				return (directory, name, blockFactory, blockSize) -> {
					Container con = new BlockFileContainer(directory, name, blockSize, directIO, blockFactory);
					return asyncWrites ? new AsyncWritingContainer(con) : con;
				};
			case MACRO_BLOCK:
				return (directory, name, blockFactory, blockSize) -> {

					Container result = new MacroBlockContainer(
							directory,
							name,
							macroBlockSize,
							directIO,
							macroBlockBufferSize,
							macroBlockTranslationBufferSize,
							macroBlockSpare,
							macroBlockCompressionType == ContainerConfigPojo.CompressionType.NONE,
							blockFactory);

					if ( asyncWrites )
						result = new AsyncWritingContainer(result);

					switch (macroBlockCompressionType) {
						case LZ4:
							result = new LZ4CompressionContainer( (Container & VariableBlockSize) result, blockSize, blockFactory);
							if ( asyncCompression )
								result = new AsyncWritingContainer(result);
							break;
						case NONE:
							break;
						default:
							throw new IllegalArgumentException(
									"Unknown CompressionType: " + macroBlockCompressionType);
					}
					return result;
				};
			default:
				throw new IllegalArgumentException("Unknown ContainerType: " + type);
		}

	}

	public ConcurrentContainerFactory toConcurrentContainerFactory() {
		switch (type) {
			case BLOCK_FILE:
				return (directory, name, blockFactory, blockSize) -> {
					ConcurrentContainer con = new ConcurrentLockingBlockFileContainer(directory, name, blockSize, directIO,
							blockFactory);
					return asyncWrites ? new ConcurrentAsyncWritingContainer(con) : con;
				};
			case MACRO_BLOCK:
				return (directory, name, blockFactory, blockSize) -> {

					ConcurrentContainer result = new ConcurrentLockingMacroBlockContainer(
							directory,
							name,
							macroBlockSize,
							directIO,
							macroBlockBufferSize,
							macroBlockTranslationBufferSize,
							macroBlockSpare,
							macroBlockCompressionType == ContainerConfigPojo.CompressionType.NONE,
							blockFactory);

					if ( asyncWrites )
						result = new ConcurrentAsyncWritingContainer(result);

					switch (macroBlockCompressionType) {
						case LZ4:
							result = new ConcurrentLZ4CompressionContainer((ConcurrentContainer & VariableBlockSize) result, blockSize, blockFactory);
							if ( asyncCompression )
								result = new ConcurrentAsyncWritingContainer(result);
							break;
						case NONE:
							break;
						default:
							throw new IllegalArgumentException(
									"Unknown CompressionType: " + macroBlockCompressionType);
					}
					return result;
				};
			default:
				throw new IllegalArgumentException("Unknown ContainerType: " + type);
		}
	}


	
	/** Describes the container type */
	public enum ContainerType { BLOCK_FILE, MACRO_BLOCK }
	
	/** Describes the compression to use */
	public enum CompressionType { NONE, LZ4 }

	/**
	 * Creates a new ContainerConfigPojo instance
	 * @param type The container type.
	 * @param blockSize The block size to use.
	 * @param directIO Flog whether to use direct I/O.
	 */
	public ContainerConfigPojo(@NonNull ContainerType type, int blockSize, boolean directIO, boolean asyncWrites) {
		this.type = type;
		this.blockSize = blockSize;
		this.directIO = directIO;
		this.asyncWrites = asyncWrites;
	}

	/** The container type */
	@NonNull
	private ContainerType type = ContainerType.BLOCK_FILE;
	
	/** The block size */
	private int blockSize = 8192;
	
	/** Indicator whether to use direct I/O */
	private boolean directIO = false;
	
	/** Delegates writing of blocks to a separate thread */
	private boolean asyncWrites = false;
	
	/** The compression to use */
	@NonNull
	private CompressionType macroBlockCompressionType = CompressionType.LZ4;
	
	/** Delegates compression to a separate thread */
	private boolean asyncCompression;
	
	/** Size of a macro block in bytes */
	private int macroBlockSize = 8192*4;
	
	/** The spare space to reserve within a macro block */
	private float macroBlockSpare = 0.1f;
	
	/** The size of the macro block buffer (in number of macro blocks) */
	private int macroBlockBufferSize = 200;
	
	/** The size of the address translation buffer (in number of macro blocks) */
	private int macroBlockTranslationBufferSize = 100;
}
