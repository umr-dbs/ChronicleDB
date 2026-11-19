package de.umr.chronicledb.index.tabplus.pages;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * Represents an inner node the the {@link AbstractTABPlusTree}. Every
 * {@link IndexEntry} holds the separator key, the id of the corresponding child
 * node and a list of materialized {@link AggregationValues aggregates}.
 * <p>
 * New entries are immediately serialized to the underlying block. Data can be
 * added via the {@link #append(IndexEntry, TABPlusIndexValueDescription)} and
 * #in
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public final class IndexPage<Key extends Comparable<Key>, Value> extends TABPlusPage<Key, Value> {

	/**
	 * Each thread has a local instance of the underlying byte buffer to avoid
	 * race conditions when modifying limit and position.
	 */
	private final ThreadLocal<ByteBuffer>	readBuffers	= new ThreadLocal<>() {

															/**
															 * {@inheritDoc}
															 */
															@Override
															protected ByteBuffer initialValue() {
																return bytes.duplicate().position(0)
																	.limit(bytes.capacity()).order(bytes.order());
															}

														};

	/**
	 * Cache for deserialized index values
	 */
	List<IndexEntry<Key, Value>>	cache;

	/**
	 * Creates a new IndexPage instance
	 * 
	 * @param block
	 *            The block holding the page's data.
	 * @param bytes
	 *            The underlying bytes
	 */
	IndexPage(Block block, ByteBuffer bytes) {
		super(block, bytes);
		this.cache = new ArrayList<>((block.getSize() - OFFSET_DATA_START) / 16);
		final int ec = getEntryCount();
		for (int i = 0; i < ec; i++) {
			cache.add(null);
		}
	}

	/**
	 * Private copy constructor.
	 * 
	 * @param block
	 *            The block holding the page's data.
	 * @param bytes
	 *            The data.
	 * @param cpy
	 *            The page to copy.
	 */
	private IndexPage(Block block, ByteBuffer bytes, IndexPage<Key, Value> cpy) {
		super(block, bytes);
		this.cache = new ArrayList<>(cpy.cache);
		this.bytes.limit(cpy.bytes.limit());
	}

	/**
	 * @return A thread local read buffer.
	 */
	private ByteBuffer getReadBuffer() {
		return readBuffers.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected int getMinimumCapacity(TABPlusIndexValueDescription<Key, Value> desc) {
		return getEntryOffset(getEntryCount(), desc);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public IndexPage<Key, Value> copy(BlockFactory bf) {
		Block src = getBlock();
		Block cpy = bf.create(src.getSize());
		ByteBuffer cpyBytes = cpy.getBytes();
		cpyBytes.put(src.getBytes());
		return new IndexPage<>(cpy,cpyBytes,this);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isLeaf() {
		return false;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isIndex() {
		return true;
	}

	/**
	 * Appends the given index entry to this page if possible (i.e., sufficient
	 * space is present). No checks on the correct order are applied. The caller
	 * is responsible for maintaining the correct key-order.
	 * 
	 * @param entry
	 *            The index entry to append.
	 * @param desc
	 *            The value description.
	 * @return On success, the result contains the index within this page of the
	 *         appended entry.
	 */
	public OptionalInt append(IndexEntry<Key, Value> entry, TABPlusIndexValueDescription<Key, Value> desc) {
		if ( getEntriesLeft(desc) < 1 )
			return OptionalInt.empty();

		final int oldCount = getEntryCount();
		desc.getIndexEntrySerializer().serialize(entry, bytes.position(getEntryOffset(oldCount, desc)));
		setEntryCount(oldCount + 1);
		cache.add(entry);
		return OptionalInt.of(oldCount);
	}

	/**
	 * Inserts the given index entry to this node if possible (i.e., sufficient
	 * space is present). This method takes care, that the index entry is
	 * inserted at the correct position according to the natural order of the
	 * key-type.
	 * 
	 * @param entry
	 *            The index entry to append.
	 * @param desc
	 *            The value description.
	 * @return On success, the result contains the index within this page of the
	 *         appended index entry.
	 */
	public OptionalInt insert(IndexEntry<Key, Value> entry, TABPlusIndexValueDescription<Key, Value> desc) {
		if ( getEntriesLeft(desc) < 1 )
			return OptionalInt.empty();

		final int oldCount = getEntryCount();
		int insertIndex = 0;

		ByteBuffer work = getReadBuffer();
		for (; insertIndex < oldCount; insertIndex++) {
			Key childKey = desc.getKeySerializer().deserialize(work.position(getEntryOffset(insertIndex, desc)));
			if ( entry.getKey().compareTo(childKey) < 0 )
				break;
		}

		// Regular append
		if ( insertIndex == oldCount )
			return append(entry, desc);

		// Else
		final int entrySize = desc.getIndexEntrySerializer().getSerializedSize();
		ByteBuffer tmp = ByteBuffer.allocate((oldCount - insertIndex) * entrySize);
		tmp.put(bytes.duplicate().position(getEntryOffset(insertIndex, desc)).limit(getEntryOffset(oldCount, desc)));
		desc.getIndexEntrySerializer().serialize(entry, bytes.position(getEntryOffset(insertIndex, desc)));
		bytes.put(tmp.flip());
		setEntryCount(oldCount + 1);
		cache.add(insertIndex, entry);
		return OptionalInt.of(insertIndex);
	}

	/**
	 * Inserts the given index entry at the specified position if possible (i.e., sufficient
	 * space is present).
	 *
	 * @param position
	 * 			  The position where the entry should be placed.
	 * @param entry
	 *            The index entry to append.
	 * @param desc
	 *            The value description.
	 * @return On success, the result contains the index within this page of the
	 *         appended index entry.
	 */
	public OptionalInt insertAtPosition(int position, IndexEntry<Key, Value> entry, TABPlusIndexValueDescription<Key, Value> desc) {
		if ( getEntriesLeft(desc) < 1 )
			return OptionalInt.empty();

		final int oldCount = getEntryCount();

		// Regular append
		if ( position == oldCount )
			return append(entry, desc);

		// Else
		final int entrySize = desc.getIndexEntrySerializer().getSerializedSize();
		ByteBuffer tmp = ByteBuffer.allocate((oldCount - position) * entrySize);
		tmp.put(bytes.duplicate().position(getEntryOffset(position, desc)).limit(getEntryOffset(oldCount, desc)));
		desc.getIndexEntrySerializer().serialize(entry, bytes.position(getEntryOffset(position, desc)));
		bytes.put(tmp.flip());
		setEntryCount(oldCount + 1);
		cache.add(position, entry);
		return OptionalInt.of(position);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public SplitResult<Key, Value> split(TABPlusConfig<Key, Value> config) {
		if ( cache.isEmpty() )
			throw new IllegalStateException("Cannot split empty leaf.");

		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();
		final int entrySize = desc.getIndexEntrySerializer().getSerializedSize();
		final int splitIndex = (((bytes.limit() - OFFSET_DATA_START) / 2) + (entrySize - 1)) / entrySize;

		// Create sibling
		IndexPage<Key, Value> sibling = TABPlusPage.create(config, getLevel(), 0f).asIndex();

		// Do not move single entry
		if ( splitIndex < cache.size() ) {
			final int beginOffset = OFFSET_DATA_START + (splitIndex * entrySize);
			final int endOffset = OFFSET_DATA_START + (cache.size() * entrySize);

			// Copy entry bytes
			sibling.bytes.position(OFFSET_DATA_START).put(bytes.duplicate().position(beginOffset).limit(endOffset));
			// Set entry count
			sibling.setEntryCount(cache.size() - splitIndex);

			// Transfer cache entries
			List<IndexEntry<Key, Value>> transfer = cache.subList(splitIndex, cache.size());
			sibling.cache.addAll(transfer);

			// Remove transferred entries from this cache
			transfer.clear();
			setEntryCount(cache.size());
		}
		return new SplitResult<>(sibling, getMaxKey(desc).orElseThrow());
	}

	/**
	 * @param desc
	 *            The index value description.
	 * @return <code>true</code> if no entries can be added to this page,
	 *         <code>false</code> otherwise
	 */
	public boolean isFull(TABPlusIndexValueDescription<Key, Value> desc) {
		return getEntriesLeft(desc) == 0;
	}

	/**
	 * Returns the number of entries that can be added to this page.
	 * 
	 * @param desc
	 *            The index value description.
	 * @return The number of entries that can be added to this page.
	 */
	public int getEntriesLeft(TABPlusIndexValueDescription<Key, Value> desc) {
		int remaining = bytes.limit() - getEntryOffset(getEntryCount(), desc);
		return remaining / desc.getIndexEntrySerializer().getSerializedSize();
	}

	/**
	 * Retrieves the first index entry of this page whose separator key is
	 * greater or equal to the given key.
	 * 
	 * @param key
	 *            The minimum key.
	 * @param desc
	 *            The index value description.
	 * @return The first index entry of this page whose separator key is greater
	 *         or equal to the given key.
	 */
	public Optional<IndexEntry<Key, Value>> findFirst(Key key, TABPlusIndexValueDescription<Key, Value> desc) {
		final Iterator<IndexEntry<Key, Value>> ei = findAll(key, desc);
		return ei.hasNext() ? Optional.of(ei.next()) : Optional.empty();
	}

	/**
	 * Retrieves the first index entry of this page whose separator key is
	 * greater or equal to the given key. In addition to the index entry, it
	 * provides the index of this entry within this page.
	 * 
	 * @param key
	 *            The minimum key.
	 * @param desc
	 *            The index value description.
	 * @return The first index entry of this page whose separator key is greater
	 *         or equal to the given key.
	 */
	public Optional<KeyValue<Integer, IndexEntry<Key, Value>>> findFirstWithIndex(Key key,
		TABPlusIndexValueDescription<Key, Value> desc) {
		final Iterator<KeyValue<Integer, IndexEntry<Key, Value>>> ei = findAllWithIndex(key, desc);
		return ei.hasNext() ? Optional.of(ei.next()) : Optional.empty();
	}

	/**
	 * Updates the index entry at the given position with the new value.
	 * 
	 * @param index
	 *            The index of the entry to update.
	 * @param newEntry
	 *            The new entry.
	 * @param desc
	 *            The index value description.
	 */
	public void updateEntry(int index, IndexEntry<Key, Value> newEntry, TABPlusIndexValueDescription<Key, Value> desc) {
		final int childCount = getEntryCount();
		assert index >= 0 && index < childCount;

		desc.getIndexEntrySerializer().serialize(newEntry, bytes.position(getEntryOffset(index, desc)));
		cache.set(index, newEntry);
	}

	/**
	 * Iterates all entries of this page whose separator key is greater or equal
	 * to the given key.
	 * 
	 * @param key
	 *            The minimum key.
	 * @param desc
	 *            The index value description.
	 * @return An iterator enumerating all entries of this page whose separator
	 *         key is greater or equal to the given key.
	 */
	public Iterator<IndexEntry<Key, Value>> findAll(Key key, TABPlusIndexValueDescription<Key, Value> desc) {
		final int childCount = getEntryCount();
		ByteBuffer work = getReadBuffer();

		// Find the smallest index of an entry with a key greater or equal to the queried key
		final int begin = binSearch(key, work, childCount-1, desc );

		if ( begin < childCount ) {
			return new Iterator<>() {

				int next = begin;

				@Override
				public boolean hasNext() {
					return next < childCount;
				}

				@Override
				public IndexEntry<Key, Value> next() {
					return getEntryInt(next++, desc);
				}

			};
		}
		else {
			return Collections.emptyIterator();
		}
	}

	/**
	 * Performs binary search to find the smallest index of an entry with a key greater or equal to <code>key</code>.
	 * @param key The key to search for.
	 * @param work The bytebuffer.
	 * @param high The max index.
	 * @param desc The index value description.
	 * @return The smallest index of an entry with a key greater or equal to <code>key</code>.
	 */
	private int binSearch(Key key, ByteBuffer work, int high, TABPlusIndexValueDescription<Key,Value> desc) {
		int low = 0;
		while (low <= high) {
			int mid = (low + high) >>> 1;
			Key midVal = desc.getKeySerializer().deserialize(work.position(getEntryOffset(mid, desc)));
			int cmp = midVal.compareTo(key);

			if (cmp < 0)
				low = mid + 1;
			else // Continue search even when midVal is equal to key to find leftmost occurrence
				high = mid - 1;
		}
		return low;
	}

	/**
	 * Iterates all entries of this page whose separator key is greater or equal
	 * to the given key.
	 *
	 * @param key
	 *            The minimum key.
	 * @param desc
	 *            The index value description.
	 * @return An iterator enumerating all entries of this page whose separator
	 *         key is greater or equal to the given key.
	 */
	public Iterator<KeyValue<Integer,IndexEntry<Key, Value>>> findAllWithIndex(Key key, TABPlusIndexValueDescription<Key, Value> desc) {
		final int childCount = getEntryCount();
		ByteBuffer work = getReadBuffer();

		// Find the smallest index of an entry with a key greater or equal to the queried key
		final int begin = binSearch(key, work, childCount-1, desc );

		if ( begin < childCount ) {
			return new Iterator<>() {

				int next = begin;

				@Override
				public boolean hasNext() {
					return next < childCount;
				}

				@Override
				public KeyValue<Integer,IndexEntry<Key, Value>> next() {
					return new KeyValue<>(next, getEntryInt(next++,desc));
				}

			};
		}
		else {
			return Collections.emptyIterator();
		}
	}

	/**
	 * Returns the first index entry of this page (i.e., the one with the
	 * smallest separator key).
	 * 
	 * @param desc
	 *            The index value description.
	 * @return The first index entry of this page
	 */
	public Optional<IndexEntry<Key, Value>> getFirstChild(TABPlusIndexValueDescription<Key, Value> desc) {
		if ( isEmpty() )
			return Optional.empty();
		return Optional.of(getEntryInt(0, desc));
	}

	/**
	 * Returns the last index entry of this page (i.e., the one with the
	 * largest separator key).
	 *
	 * @param desc
	 *            The index value description.
	 * @return The last index entry of this page
	 */
	public Optional<IndexEntry<Key, Value>> getLastChild(TABPlusIndexValueDescription<Key, Value> desc) {
		int entryCount = getEntryCount();
		if ( entryCount == 0 )
			return Optional.empty();
		return Optional.of(getEntryInt(entryCount-1, desc));
	}

	/**
	 * Returns the entry at the given position.
	 * @param index
	 * 			  The index of the entry to retrieve.
	 * @param desc
	 *            The index value description.
	 * @return The first index entry of this page
	 */
	public Optional<IndexEntry<Key,Value>> getEntry(int index, TABPlusIndexValueDescription<Key, Value> desc) {
		int entryCount = getEntryCount();
		if ( index >= 0 && index < entryCount )
			return Optional.of(getEntryInt(index,desc));
		else
			return Optional.empty();
	}

	/**
	 * Returns the last index entry of this page (i.e., the one with the
	 * largest separator key).
	 *
	 * @param desc
	 *            The index value description.
	 * @return The first index entry of this page
	 */
	public Optional<KeyValue<Integer,IndexEntry<Key, Value>>> getLastChildWithIndex(TABPlusIndexValueDescription<Key, Value> desc) {
		int entryCount = getEntryCount();
		if ( entryCount == 0 )
			return Optional.empty();
		return Optional.of(new KeyValue<>(entryCount-1, getEntryInt(entryCount-1, desc)));
	}

	public void removeLast() {
		int entryCount = getEntryCount();
		if ( entryCount > 0 ) {
			cache.remove(cache.size()-1);
			setEntryCount(entryCount - 1);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Key> getMaxKey(TABPlusIndexValueDescription<Key, Value> desc) {
		final int childCount = getEntryCount();

		if ( childCount == 0 )
			return Optional.empty();

		ByteBuffer work = getReadBuffer().position(getEntryOffset(childCount - 1, desc));
		return Optional.of(desc.getKeySerializer().deserialize(work));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<AggregationValues<Value>> computeAggregates(TABPlusIndexValueDescription<Key, Value> desc) {
		final int entryCount = getEntryCount();
		if ( entryCount == 0 )
			return Optional.empty();

		AggregationValues<Value> aggs = getEntryInt(0, desc).getAggregates();
		for (int i = 1; i < entryCount; i++) {
			aggs = aggs.merge(getEntryInt(i, desc).getAggregates());
		}
		return Optional.of(aggs);
	}

	/**
	 * Iterates all index entries stored within this page.
	 * 
	 * @param desc
	 *            The index value description.
	 * @return An iterator enumerating all index entries stored within this
	 *         page.
	 */
	public Iterator<IndexEntry<Key, Value>> iterateEntries(TABPlusIndexValueDescription<Key, Value> desc) {

		return new Iterator<>() {

			final int	max		= getEntryCount();
			int			next	= 0;

			/**
			 * {@inheritDoc}
			 */
			@Override
			public boolean hasNext() {
				return next < max;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public IndexEntry<Key, Value> next() {
				return getEntryInt(next++, desc);
			}
		};
	}

	/**
	 * Calculates the physical offset of the entry at the given index.
	 * 
	 * @param index
	 *            The index of the entry to calculate the offset for.
	 * @param desc
	 *            The index value description.
	 * @return The physical offset of the entry at the given index.
	 */
	private int getEntryOffset(int index, TABPlusIndexValueDescription<Key, Value> desc) {
		return OFFSET_DATA_START + index * desc.getIndexEntrySerializer().getSerializedSize();
	}

	/**
	 * Helper to retrieve the index entry at the given index.
	 * 
	 * @param index
	 *            The index of the entry to retrieve.
	 * @param desc
	 *            The index value description.
	 * @return The index entry at the given index.
	 */
	private IndexEntry<Key, Value> getEntryInt(int index, TABPlusIndexValueDescription<Key, Value> desc) {
		IndexEntry<Key, Value> result = cache.get(index);
		if ( result == null ) {
			ByteBuffer work = getReadBuffer().position(getEntryOffset(index, desc));
			result = desc.getIndexEntrySerializer().deserialize(work);
			cache.set(index, result);
		}
		return result;
	}
}