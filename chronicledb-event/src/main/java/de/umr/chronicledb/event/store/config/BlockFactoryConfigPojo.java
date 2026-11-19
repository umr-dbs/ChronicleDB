package de.umr.chronicledb.event.store.config;

import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/**
 * Configuration for {@link BlockFactory} creation.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlockFactoryConfigPojo {

	/**
	 * @return A {@link BlockFactory} matching this configuration
	 */
	public BlockFactory toBlockFactory() {
		switch (type) {
			case BYTE_BUFFER:
				return new ByteBufferBlockFactory(byteBufferDirect, byteBufferOrder.nioBo);
			default:
				throw new IllegalArgumentException("Unknown BlockFactoryType: " + type);
		}
	}

	/**
	 * Describes the type of block factory
	 */
	public static enum BlockFactoryType {
		BYTE_BUFFER
	};

	/**
	 * Describes the byte order to use. See {@link java.nio.ByteOrder} for more
	 * details.
	 */
	public static enum ByteOrder {

		BIG_ENDIAN(java.nio.ByteOrder.BIG_ENDIAN), LITTLE_ENDIAN(java.nio.ByteOrder.LITTLE_ENDIAN), NATIVE(
			java.nio.ByteOrder.nativeOrder());

		private final java.nio.ByteOrder nioBo;

		/**
		 * Creates a new ByteOrder instance
		 * 
		 * @param nioBo
		 */
		private ByteOrder(java.nio.ByteOrder nioBo) {
			this.nioBo = nioBo;
		}
	};

	/** The block factory type */
	@NonNull
	private BlockFactoryType	type				= BlockFactoryType.BYTE_BUFFER;

	/** Indicator whether to use direct byte buffers */
	private boolean				byteBufferDirect	= false;

	/** The byte order to use */
	@NonNull
	private ByteOrder			byteBufferOrder		= ByteOrder.NATIVE;
}
