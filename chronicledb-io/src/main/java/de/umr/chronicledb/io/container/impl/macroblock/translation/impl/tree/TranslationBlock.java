package de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.OptionalLong;

import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * 
 */
public final class TranslationBlock implements Block {

	public static int getMappingsPerBlock(int blockSize) {
		return (blockSize - OFFSET_DATA) / Long.BYTES;
	}

	public static boolean isTranslationBlock(Block block) {
		byte magic = block.getBytes().get(OFFSET_MAGIC);
		return magic == MAGIC_VALUE || magic == MAGIC_VALUE_TEMP_ROOT || magic == MAGIC_VALUE_TEMP;
	}

	public static boolean isTempRootBlock(Block block) {
		byte magic = block.getBytes().get(OFFSET_MAGIC);
		return magic == MAGIC_VALUE_TEMP_ROOT;
	}

	public static boolean isTempBlock(Block block) {
		byte magic = block.getBytes().get(OFFSET_MAGIC);
		return magic == MAGIC_VALUE_TEMP;
	}

	public static TranslationBlock create(BlockFactory blockFactory, int blockSize, int level, long startId) {
		long idRange = (long) Math.pow(getMappingsPerBlock(blockSize), level + 1);

		if ( blockSize < OFFSET_DATA + 2 * Long.BYTES )
			throw new IllegalArgumentException(String.format("Invalid block size: %d. Size must be at least %d bytes.",
				blockSize, (OFFSET_DATA + 2 * Long.BYTES)));
		else if ( startId < 0 || startId % idRange != 0 )
			throw new IllegalArgumentException(String
				.format("Invalid start id for level %d. Expected multiple of %d, got: %d.", level, idRange, startId));

		final ByteBuffer bytes = blockFactory.create(blockSize).getBytes();

		if ( bytes.capacity() != blockSize )
			throw new IllegalArgumentException(String.format("Capacity of block (%d) does not match block size (%d)",
				bytes.capacity(), blockSize));

		bytes.put(OFFSET_MAGIC, MAGIC_VALUE);
		bytes.putInt(OFFSET_LEVEL, level);
		bytes.putLong(OFFSET_FIRST_ID, startId);
		bytes.putLong(OFFSET_PREV_ID, UNMAPPED_ID);
		bytes.putLong(OFFSET_PARENT_PREV_ID, UNMAPPED_ID);

		bytes.position(OFFSET_DATA);
		while (bytes.remaining() >= Long.BYTES)
			bytes.putLong(UNMAPPED_ID);

		return new TranslationBlock(bytes.rewind());
	}

	public static TranslationBlock load(int blockSize, Block data) {
		ByteBuffer bytes = data.getBytes();

		if ( blockSize < OFFSET_DATA + 2 * Long.BYTES )
			throw new IllegalArgumentException(String.format("Invalid block size: %d. Size must be at least %d bytes.",
				blockSize, (OFFSET_DATA + 2 * Long.BYTES)));
		else if ( data.getSize() != blockSize )
			throw new IllegalArgumentException(String.format(
				"Expected block size (%d) does not match with provided block (%d).", blockSize, data.getSize()));
		else if ( bytes.capacity() != blockSize )
			throw new IllegalArgumentException(String.format("Capacity of block (%d) does not match block size (%d)",
				bytes.capacity(), blockSize));
		else if ( !isTranslationBlock(data) )
			throw new IllegalArgumentException(
				String.format(
					"Given block is not a translation block. Wrong magic byte value (expected=(%d, %d, %d), actual=%d).",
					MAGIC_VALUE, MAGIC_VALUE_TEMP_ROOT, MAGIC_VALUE_TEMP, bytes.get(OFFSET_MAGIC)));

		return new TranslationBlock(bytes.rewind());
	}

	private static final byte	MAGIC_VALUE				= 1;

	private static final byte	MAGIC_VALUE_TEMP_ROOT	= 2;

	private static final byte	MAGIC_VALUE_TEMP		= 3;

	private static final int	OFFSET_MAGIC			= 0;

	private static final int	OFFSET_LEVEL			= OFFSET_MAGIC + Byte.BYTES;

	private static final int	OFFSET_FIRST_ID			= OFFSET_LEVEL + Integer.BYTES;

	private static final int	OFFSET_PREV_ID			= OFFSET_FIRST_ID + Long.BYTES;

	private static final int	OFFSET_PARENT_PREV_ID	= OFFSET_PREV_ID + Long.BYTES;

	private static final int	OFFSET_DATA				= OFFSET_PARENT_PREV_ID + Long.BYTES;

	private static final long	UNMAPPED_ID				= Long.MIN_VALUE;

	/**
	 * The binary representation of this MacroBlock.<br>
	 * The {@link ByteBuffer#position() position} of this buffer always points
	 * the last valid byte + 1.
	 */
	private final ByteBuffer	bytes;

	private final LongBuffer	work;

	private final long			mappedIdCount;

	private final long			entryRange;

	private TranslationBlock(ByteBuffer bytes) {
		this.work = bytes.position(OFFSET_DATA).asLongBuffer();
		this.bytes = bytes.position(0);

		long tmpRange = 1;
		for (int i = 0; i < getLevel(); i++)
			tmpRange *= work.capacity();
		this.entryRange = tmpRange;
		this.mappedIdCount = this.entryRange * work.capacity();
	}

	public void setRegularBlock() {
		bytes.put(OFFSET_MAGIC, MAGIC_VALUE);
	}

	public void setTempRootBlock() {
		bytes.put(OFFSET_MAGIC, MAGIC_VALUE_TEMP_ROOT);
	}

	public void setTempBlock() {
		bytes.put(OFFSET_MAGIC, MAGIC_VALUE_TEMP);
	}

	public boolean isRegularBlock() {
		return bytes.get(OFFSET_MAGIC) == MAGIC_VALUE;
	}

	public boolean isTempRootBlock() {
		return bytes.get(OFFSET_MAGIC) == MAGIC_VALUE_TEMP_ROOT;
	}

	public boolean isTempBlock() {
		return bytes.get(OFFSET_MAGIC) == MAGIC_VALUE_TEMP;
	}

	public int getLevel() {
		return bytes.getInt(OFFSET_LEVEL);
	}

	public long getEntryRange() {
		return entryRange;
	}

	public long getIdRangeBegin() {
		return bytes.getLong(OFFSET_FIRST_ID);
	}

	public long getIdRangeEnd() {
		return getIdRangeBegin() + mappedIdCount;
	}

	public OptionalLong getPrevId() {
		long result = bytes.getLong(OFFSET_PREV_ID);
		return result == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(result);
	}

	public OptionalLong getParentPrevId() {
		long result = bytes.getLong(OFFSET_PARENT_PREV_ID);
		return result == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(result);
	}

	public void setPrevId(long id) {
		bytes.putLong(OFFSET_PREV_ID, id);
	}

	public void unsetPrevId() {
		bytes.putLong(OFFSET_PREV_ID, UNMAPPED_ID);
	}

	public void setParentPrevId(long id) {
		bytes.putLong(OFFSET_PARENT_PREV_ID, id);
	}

	public void unsetParentPrevId() {
		bytes.putLong(OFFSET_PARENT_PREV_ID, UNMAPPED_ID);
	}

	public boolean isInMappedRange(long id) {
		final long firstId = getIdRangeBegin();
		return (id >= firstId && id < firstId + mappedIdCount);
	}

	public long getTranslationOrThrow(long id) {
		return getTranslation(id).orElseThrow(() -> new IllegalArgumentException(
			String.format("ID %d has no corresponding mapping in level %d.", id, getLevel())));
	}

	public OptionalLong getTranslation(long id) {
		if ( !isInMappedRange(id) )
			throw new IllegalArgumentException(String.format("ID %d not in range of this Translation block.", id));
		final int pos = (int) ((id - getIdRangeBegin()) / entryRange);
		long result = work.get(pos);
		return result == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(result);
	}

	public OptionalLong updateTranslation(long id, long mapping) {
		return setTranslation(id,mapping);
	}

	public OptionalLong removeTranslation(long id) {
		return setTranslation(id, UNMAPPED_ID);
	}

	private OptionalLong setTranslation(long id, long mapping) {
		if ( !isInMappedRange(id) )
			throw new IllegalArgumentException(String.format("ID %d not in range of this Translation block.", id));
		final int pos = (int) ((id - getIdRangeBegin()) / entryRange);
		long current = work.get(pos);
		work.put(pos, mapping);
		return current == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(current);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSize() {
		return bytes.capacity();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ByteBuffer getBytes() {
		return bytes.duplicate().order(bytes.order());
	}
}
