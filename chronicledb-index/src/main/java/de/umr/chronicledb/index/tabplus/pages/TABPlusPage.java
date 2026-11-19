package de.umr.chronicledb.index.tabplus.pages;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalLong;

import de.umr.chronicledb.common.util.Constants;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Base class for pages of the {@link AbstractTABPlusTree}.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public abstract class TABPlusPage<Key extends Comparable<Key>, Value> {

	/** Leaf level constant */
	public static final short	LEAF_LEVEL			= 0;

	/** Internal mapping for unset page reference */
	private static final long	UNMAPPED_POINTER	= Long.MIN_VALUE;

	/**
	 * Computes the maximum number of index entries within a {@link IndexPage}
	 * of the given specification.
	 * 
	 * @param <Key>
	 *            The key type.
	 * @param <Value>
	 *            The value type.
	 * @param blockSize
	 *            The size of the backing block.
	 * @param spare
	 *            The spare space to use in [0,1).
	 * @param desc
	 *            The index description.
	 * @return The maximum number of index entries within a {@link IndexPage} of
	 *         the given specification.
	 */
	public static <Key extends Comparable<Key>, Value> int getIndexEntryCount(int blockSize, float spare,
		TABPlusIndexValueDescription<Key, Value> desc) {
		int capacity = blockSize - (int) (blockSize * spare) - OFFSET_DATA_START;
		int entrySize = desc.getIndexEntrySerializer().getSerializedSize();
		return capacity / entrySize;
	}

	/**
	 * Creates a new page for the given level. This is either a {@link LeafPage}
	 * if the given level equals {@link #LEAF_LEVEL} or an {@link IndexPage}
	 * otherwise.
	 * 
	 * @param <Key>
	 *            The key type.
	 * @param <Value>
	 *            The value type.
	 * @param config
	 *            The index configuration.
	 * @param level
	 *            The level of the page to create.
	 * @param spare
	 *            The spare space to use in [0,1).
	 * @return A new page for the given level.
	 */
	public static <Key extends Comparable<Key>, Value> TABPlusPage<Key, Value> create(TABPlusConfig<Key, Value> config,
		int level, float spare) {
		assert level >= LEAF_LEVEL;
		assert level <= Constants.USHORT_MAX_VALUE;
		assert spare >= 0.0 && spare < 1.0f;
		Block block = config.getBlockFactory().create(config.getBlockSize());
		ByteBuffer bytes = block.getBytes();

		bytes.putShort(OFFSET_LEVEL, (short) level);
		bytes.putLong(OFFSET_PREV, UNMAPPED_POINTER);
		bytes.putLong(OFFSET_NEXT, UNMAPPED_POINTER);
		bytes.putShort(OFFSET_ENTRY_COUNT, (short) 0);

		TABPlusPage<Key, Value> result = level == LEAF_LEVEL ? new LeafPage<>(config, block, bytes) : new IndexPage<>(block, bytes);
		final int targetLimit = result.bytes.capacity() - (int) (result.bytes.capacity() * spare);
		result.bytes.limit(targetLimit);
		return result;
	}

	/**
	 * Loads a page from the given block. Not that when loading a page, there is
	 * no spare space reserved.
	 * 
	 * @param <Key>
	 *            The key type.
	 * @param <Value>
	 *            The value type.
	 * @param config
	 *            The index configuration.
	 * @param block
	 *            The block containing the page's bytes.
	 * @return The loaded page.
	 */
	public static <Key extends Comparable<Key>, Value> TABPlusPage<Key, Value> load(TABPlusConfig<Key, Value> config,
		Block block) {
		return load(config, block, 0f);
	}

	/**
	 * Loads a page from the given block. Not that when loading a page, there is
	 * no spare space reserved.
	 * 
	 * @param <Key>
	 *            The key type.
	 * @param <Value>
	 *            The value type.
	 * @param config
	 *            The index configuration.
	 * @param block
	 *            The block containing the page's bytes.
	 * @param spare
	 *            The spare space to reserve in [0,1).
	 * @return The loaded page.
	 */
	public static <Key extends Comparable<Key>, Value> TABPlusPage<Key, Value> load(TABPlusConfig<Key, Value> config,
		Block block, float spare) {
		assert block.getSize() == config.getBlockSize();
		ByteBuffer blockBytes = block.getBytes();
		assert blockBytes.remaining() == block.getSize();
		short level = blockBytes.getShort(OFFSET_LEVEL);
		TABPlusPage<Key, Value> result = level == LEAF_LEVEL ? new LeafPage<>(config, block, blockBytes) : new IndexPage<>(block, blockBytes);

		final int targetLimit = result.bytes.capacity() - (int) (result.bytes.capacity() * spare);
		// Set spare
		result.bytes.limit(Math.max(targetLimit, result.getMinimumCapacity(config.getValueDescription())));
		return result;
	}

	/** The byte position of the level information */
	private static final int	OFFSET_LEVEL		= 0;

	/** The byte position of the previous sibling reference */
	private static final int	OFFSET_PREV			= OFFSET_LEVEL + Short.BYTES;

	/** The byte position of the next sibling reference */
	private static final int	OFFSET_NEXT			= OFFSET_PREV + Long.BYTES;

	/** The byte position of the entry count information */
	private static final int	OFFSET_ENTRY_COUNT	= OFFSET_NEXT + Long.BYTES;

	/** The byte position of the first entry */
	static final int			OFFSET_DATA_START	= OFFSET_ENTRY_COUNT + Short.BYTES;

	/** The backing block instance */
	private final Block			block;

	/** A reference to the backing block's byte buffer */
	protected final ByteBuffer	bytes;

	/**
	 * Creates a new TABPlusPage instance.
	 * 
	 * @param block
	 *            The backing block
	 * @param spare
	 *            The spare space to reserve (in [0,1)).
	 */
	TABPlusPage(Block block, ByteBuffer bytes) {
		this.block = block;
		this.bytes = bytes;
	}

	/**
	 * @param desc
	 * @return The minimum required capacity to hold all current entries
	 */
	protected abstract int getMinimumCapacity(TABPlusIndexValueDescription<Key, Value> desc);

	/**
	 * Makes the reserved spare space available for inserts. This method has no
	 * effect, if there was no reserved spare space.
	 */
	public final void discardSpare() {
		this.bytes.limit(this.bytes.capacity());
	}

	/**
	 * @return The level of the tree.
	 */
	public final int getLevel() {
		return Short.toUnsignedInt(bytes.getShort(OFFSET_LEVEL));
	}

	/**
	 * @return The number of entries stored in this page.
	 */
	public int getEntryCount() {
		return Short.toUnsignedInt(bytes.getShort(OFFSET_ENTRY_COUNT));
	}

	/**
	 * Sets the number of entries stored in this page.
	 * 
	 * @param value
	 *            The number to set.
	 */
	final void setEntryCount(int value) {
		assert value >= 0 && value < Constants.USHORT_MAX_VALUE;
		bytes.putShort(OFFSET_ENTRY_COUNT, (short) value);
	}

	/**
	 * @return The reference to the previous sibling of this page.
	 */
	public final OptionalLong getPrev() {
		long value = bytes.getLong(OFFSET_PREV);
		return value == UNMAPPED_POINTER ? OptionalLong.empty() : OptionalLong.of(value);
	}

	/**
	 * Sets the reference to the previous sibling of this page.
	 * 
	 * @param value
	 *            The reference.
	 */
	public final void setPrev(OptionalLong value) {
		bytes.putLong(OFFSET_PREV, value.orElse(UNMAPPED_POINTER));
	}

	/**
	 * @return The reference to the next sibling of this page.
	 */
	public final OptionalLong getNext() {
		long value = bytes.getLong(OFFSET_NEXT);
		return value == UNMAPPED_POINTER ? OptionalLong.empty() : OptionalLong.of(value);
	}

	/**
	 * Sets the reference to the next sibling of this page.
	 * 
	 * @param value
	 *            The reference.
	 */
	public final void setNext(OptionalLong value) {
		bytes.putLong(OFFSET_NEXT, value.orElse(UNMAPPED_POINTER));
	}

	/**
	 * @return <code>true</code> if this page contains no entries,
	 *         <code>false</code> otherwise.
	 */
	public final boolean isEmpty() {
		return getEntryCount() == 0;
	}

	public Block getBlock() {
		return block;
	}

	/**
	 * @return <code>true</code> if this page is a leaf page, <code>false</code>
	 *         otherwise.
	 */
	public abstract boolean isLeaf();

	/**
	 * @return <code>true</code> if this page is an index page,
	 *         <code>false</code> otherwise.
	 */
	public abstract boolean isIndex();

	/**
	 * Casts this page to a leaf page if possible.
	 * 
	 * @return This page as {@link LeafPage}
	 * @throws IllegalStateException
	 *             If this page is not a leaf page.
	 */
	public final LeafPage<Key, Value> asLeaf() {
		if ( isLeaf() )
			return (LeafPage<Key, Value>) this;
		else
			throw new IllegalStateException("This is not a leaf page.");
	}

	/**
	 * Casts this page to an index page if possible.
	 * 
	 * @return This page as {@link IndexPage}
	 * @throws IllegalStateException
	 *             If this page is not an index page.
	 */
	public final IndexPage<Key, Value> asIndex() {
		if ( isIndex() )
			return (IndexPage<Key, Value>) this;
		else
			throw new IllegalStateException("This is not an index page.");
	}

	/**
	 * Creates a copy this this page.
	 * 
	 * @param blockFactory
	 *            The factory to allocate a backing block for the new page.
	 * @return A new independent copy of this page.
	 */
	public abstract TABPlusPage<Key, Value> copy(BlockFactory blockFactory);

	/**
	 * @param desc
	 *            The index description.
	 * @return The largest key of this page.
	 */
	public abstract Optional<Key> getMaxKey(TABPlusIndexValueDescription<Key, Value> desc);

	/**
	 * Computes all aggregate values according to the given description over all
	 * entries of this page.
	 * 
	 * @param desc
	 *            The index description.
	 * @return All aggregate values according to desc over all entries of this
	 *         page.
	 */
	public abstract Optional<AggregationValues<Value>> computeAggregates(TABPlusIndexValueDescription<Key, Value> desc);

	/**
	 * Splits this node moving some of its entries into a new page. All entries
	 * in the resulting page will have a larger key than the remaining entries
	 * in this page. The split is size based. This means that the resulting
	 * sibling may be empty if this method is called on an underful node.
	 * 
	 * @param config
	 *            The index configuration
	 * @return A split result holding the separator key and the resulting right
	 *         sibling of the split operation.
	 * @throws IllegalStateException
	 *             If this method is invoked on an empty page
	 */
	public abstract SplitResult<Key,Value> split(TABPlusConfig<Key, Value> config) throws IllegalStateException;

	/**
	 * Represents the result of a page split.
	 */
	public static class SplitResult<Key extends Comparable<Key>, Value> {

		/** The separator between the the current page and the new sibling. */
		private final TABPlusPage<Key, Value>	newPage;

		/** The new sibling */
		private final Key						separator;

		/**
		 * Creates a new SplitResult instance
		 * 
		 * @param newPage
		 * @param separator
		 */
		public SplitResult(TABPlusPage<Key, Value> newPage, Key separator) {
			this.newPage = newPage;
			this.separator = separator;
		}

		/**
		 * @return The separator between the the current page and the new
		 *         sibling.
		 */
		public Key getSeparator() {
			return separator;
		}

		/**
		 * @return The new sibling.
		 */
		public TABPlusPage<Key, Value> getNewPage() {
			return this.newPage;
		}
	}
}
