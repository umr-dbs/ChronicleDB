package de.umr.chronicledb.index.tabplus.pages;

import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Predicate;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * A leaf page of the {@link AbstractTABPlusTree}. LeafPages contain the actual Value
 * entries.
 * 
 * @param <Key>
 *            The index key type.
 * @param <Value>
 *            The index value type.
 */
public final class LeafPage<Key extends Comparable<Key>, Value> extends TABPlusPage<Key, Value> {

	/** The cache for already deserialized values */
	List<CacheEntry<Value>> cache;

	/**
	 * Creates a new LeafPage instance from the given block. The resulting
	 * instances takes ownership of the block.
	 * 
	 * @param config
	 *            The index configuration.
	 * @param block
	 *            The block.
	 */
	LeafPage(TABPlusConfig<Key, Value> config, Block block, ByteBuffer bytes) {
		super(block, bytes);
		cache = new ArrayList<>(256);
		bytes.position(OFFSET_DATA_START);
		final int ec = super.getEntryCount();
		for (int i = 0; i < ec; i++) {
			final int offset = bytes.position();
			final Value value = config.getValueDescription().getValueSerializer().deserialize(bytes);
			cache.add(new CacheEntry<>(offset, value));
		}

	}

	/**
	 * Copy constructor, internal use only. The resulting instances takes
	 * ownership of the block.
	 * 
	 * @param block
	 *            The block containing a copy of cpy's binary representation.
	 * @param cpy
	 *            The page that is copied.
	 */
	private LeafPage(Block block, ByteBuffer bytes, LeafPage<Key, Value> cpy) {
		super(block, bytes);
		this.cache = new ArrayList<>(cpy.cache);
		this.bytes.position(cpy.bytes.position());
		this.bytes.limit(cpy.bytes.limit());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public LeafPage<Key, Value> copy(BlockFactory bf) {
		Block src = getBlock();
		Block cpy = bf.create(src.getSize());
		ByteBuffer cpyBytes = cpy.getBytes();
		cpyBytes.put(src.getBytes());
		return new LeafPage<>(cpy, cpyBytes, this);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isLeaf() {
		return true;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isIndex() {
		return false;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected int getMinimumCapacity(TABPlusIndexValueDescription<Key, Value> desc) {
		return bytes.position();
	}

	/**
	 * Appends the given value to this leaf if possible (i.e., sufficient space
	 * is present). No checks on the correct order are applied. The caller is
	 * responsible for maintaining the correct key-order.
	 * 
	 * @param value
	 *            The value to append.
	 * @param desc
	 *            The value description.
	 * @return On success, the result contains the index within this leaf of the
	 *         appended value.
	 */
	public OptionalInt append(Value value, IndexValueDescription<Key, Value> desc) {

		final int offset = bytes.position();

		try {
			desc.getValueSerializer().serialize(value, bytes);
			cache.add(new CacheEntry<>(offset, value));
			return OptionalInt.of(cache.size() - 1);
		}
		catch (BufferOverflowException oe) {
			bytes.position(offset);
			return OptionalInt.empty();
		}
	}

	/**
	 * Inserts the given value to this leaf if possible (i.e., sufficient space
	 * is present). This method takes care, that the value is inserted at the
	 * correct position according to the natural order of the key-type.
	 * 
	 * @param value
	 *            The value to append.
	 * @param desc
	 *            The value description.
	 * @return On success, the result contains the index within this leaf of the
	 *         appended value.
	 */
	public OptionalInt insert(Value value, IndexValueDescription<Key, Value> desc) {
		OptionalInt appendResult = append(value, desc);

		// Move to right position
		if ( appendResult.isPresent() ) {
			CacheEntry<Value> newEntry = cache.remove(appendResult.getAsInt());
			final int length = bytes.position() - newEntry.offset;

			// Compute position
			final Key newKey = desc.getKeyFunc().apply(value);
			int insertIndex = 0;
			for (; insertIndex < cache.size(); insertIndex++) {
				CacheEntry<Value> ce = cache.get(insertIndex);
				if ( newKey.compareTo(desc.getKeyFunc().apply(ce.getValue())) < 0 )
					break;
			}

			// Was an append
			if ( insertIndex == cache.size() ) {
				cache.add(newEntry);
				return appendResult;
			}

			// Move bytes
			final int insertBegin = cache.get(insertIndex).offset;
			ByteBuffer tmp = ByteBuffer.allocate(bytes.position() - insertBegin);
			tmp.put(this.bytes.duplicate().position(insertBegin).limit(bytes.position()));
			bytes.position(insertBegin);
			// Write new entry
			bytes.put(tmp.position(tmp.capacity() - length).limit(tmp.capacity()));
			// Write old entries
			bytes.put(tmp.position(0).limit(tmp.capacity() - length));

			// adjust cache
			cache.add(insertIndex, new CacheEntry<>(insertBegin, value));

			for (int i = insertIndex + 1; i < cache.size(); i++) {
				CacheEntry<Value> ce = cache.get(i);
				cache.set(i, new CacheEntry<>(ce.getOffset() + length, ce.value));
			}
			return OptionalInt.of(insertIndex);
		}
		else {
			return appendResult;
		}
	}

	/**
	 * Updates the first value stored in this page which fulfills the given predicate with the new value.
	 * It is assumed the new value has the exact same serialized size as the old value, so that no shifting
	 * of following entries or page split is necessary.
	 * @param elem
	 * @param desc
	 * @param pred
	 * @return
	 */
	public boolean updateFirst(KeyValue<Key, Value> elem, IndexValueDescription<Key, Value> desc, Predicate<Value> pred) {
		final Key key = elem.getKey();
		int index = findStartIndex(key, desc);
		for (; index < getEntryCount(); ++index) {
			final CacheEntry<Value> cacheEntryToUpdate = cache.get(index);
			if (pred.test(cacheEntryToUpdate.getValue())) {
				final int bufferPos = bytes.position();
				bytes.position(cacheEntryToUpdate.getOffset());
				desc.getValueSerializer().serialize(elem.getValue(), bytes);
				bytes.position(bufferPos);
				cache.set(index, new CacheEntry<>(cacheEntryToUpdate.getOffset(), elem.getValue()));
				return true;
			}
		}
		return false;
	}

	private int findStartIndex(Key key, IndexValueDescription<Key, Value> desc) {
		int index = 0;
		while (index < cache.size() - 1 && desc.getKeyFunc().apply(cache.get(index).getValue()).compareTo(key) < 0) {
			++index;
		}
		return index;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public SplitResult<Key,Value> split(TABPlusConfig<Key, Value> config) {
		if ( cache.isEmpty() )
			throw new IllegalStateException("Cannot split empty leaf.");

		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();
		int splitOffset = (bytes.limit() - OFFSET_DATA_START) / 2 + OFFSET_DATA_START;

		// Find split index
		int splitIndex;
		for (splitIndex = 1; splitIndex < cache.size(); splitIndex++) {
			CacheEntry<Value> splitEntry = cache.get(splitIndex);
			if ( splitEntry.getOffset() >= splitOffset ) {
				splitOffset = splitEntry.getOffset();
				break;
			}
		}

		// Create sibling
		LeafPage<Key, Value> sibling = TABPlusPage.create(config, LEAF_LEVEL, 0f).asLeaf();

		// Do not move single entry
		if ( splitIndex < cache.size() ) {
			sibling.bytes.put(bytes.duplicate().position(splitOffset).limit(bytes.position()));
			sibling.setEntryCount(cache.size() - splitIndex);
			final int offsetDelta = splitOffset - OFFSET_DATA_START;
			for (int i = splitIndex; i < cache.size(); i++) {
				CacheEntry<Value> trans = cache.get(i);
				sibling.cache.add(new CacheEntry<>(trans.getOffset() - offsetDelta, trans.getValue()));
			}

			// Remove from current entry
			cache.subList(splitIndex, cache.size()).clear();
			setEntryCount(cache.size());
			bytes.position(splitOffset);
		}
		return new SplitResult<>(sibling, getMaxKey(desc).orElseThrow());
	}



	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getEntryCount() {
		return cache.size();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Block getBlock() {
		setEntryCount(cache.size());
		return super.getBlock();
	}

	public Iterator<Value> iterateEntries() {
		final Iterator<CacheEntry<Value>> src = cache.iterator();
		return new Iterator<Value>() {
			@Override
			public boolean hasNext() {
				return src.hasNext();
			}

			@Override
			public Value next() {
				return src.next().value;
			}
		};
	}

	/**
	 * Retrieves the entry at the given index.
	 * 
	 * @param index
	 *            The index of the entry to retrieve.
	 * @return The entry at the given index.
	 */
	public Optional<Value> getEntry(int index) {
		assert index >= 0;
		if ( index >= cache.size() )
			return Optional.empty();
		return Optional.of(cache.get(index).getValue());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Key> getMaxKey(TABPlusIndexValueDescription<Key, Value> desc) {
		if ( cache.isEmpty() )
			return Optional.empty();
		else
			return Optional.of(desc.getKeyFunc().apply(cache.get(cache.size() - 1).getValue()));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<AggregationValues<Value>> computeAggregates(TABPlusIndexValueDescription<Key, Value> desc) {
		if ( cache.isEmpty() )
			return Optional.empty();

		final Iterator<Value> vIter = new Iterator<>() {

			final Iterator<CacheEntry<Value>> src = cache.iterator();
			
			@Override
			public boolean hasNext() {
				return src.hasNext();
			}

			@Override
			public Value next() {
				return src.next().value;
			}
		};
		
		return Optional.of(desc.getAggregationConfig().applyAll(vIter));
	}

	/**
	 * Calculates the configured aggregates over all entries within this leaf
	 * that fall into the given key-range.
	 * 
	 * @param keyRange
	 *            The key-range to calculate the aggregates for.
	 * @param desc
	 *            The index value description.
	 * @return The configured aggregates over all entries within this leaf that
	 *         fall into the given key-range.
	 */
	public AggregationValues<Value> getAggregates(Range<Key> keyRange,
		TABPlusIndexValueDescription<Key, Value> desc) {
		
		final Iterator<Value> values = new Iterator<>() {

			private final Iterator<CacheEntry<Value>> src = cache.iterator();
			
			private Value next = computeNext();
			
			@Override
			public boolean hasNext() {
				return next != null;
			}

			@Override
			public Value next() {
				final Value result = next;
				next = computeNext();
				return result;
			}
			
			private Value computeNext() {
				while ( src.hasNext() ) {
					Value v = src.next().getValue();
					final Key key = desc.getKeyFunc().apply(v);
					if ( keyRange.contains(key) ) 
						return v;
					else if ( keyRange.isLeftOf(key) ) {
						return null;
					}
				}
				return null;
			}
		};
		
		return desc.getAggregationConfig().applyAll(values);
	}

	/**
	 * Summarizes a stored value and its position in the binary representation
	 * of this LeafPage.
	 */
	static final class CacheEntry<Value> {

		/**
		 * The position of the serialized value within the enclosing page's
		 * binary representation.
		 */
		private final int	offset;
		/** The value. */
		private final Value	value;

		/**
		 * Creates a new CacheEntry instance
		 * 
		 * @param offset
		 *            The position of the serialized value within the enclosing
		 *            page's binary representation.
		 * @param value
		 *            The value.
		 */
		CacheEntry(int offset, Value value) {
			this.offset = offset;
			this.value = value;
		}

		/**
		 * @return The value.
		 */
		public Value getValue() {
			return value;
		}

		/**
		 * @return The position of the serialized value within the enclosing
		 *         page's binary representation.
		 */
		public int getOffset() {
			return offset;
		}
	}
}