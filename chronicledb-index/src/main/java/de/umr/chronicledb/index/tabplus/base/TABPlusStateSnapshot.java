package de.umr.chronicledb.index.tabplus.base;

import java.util.List;

import de.umr.chronicledb.common.query.range.Range;

/**
 * A snapshot of an {@link AbstractTABPlusTree}. The snapshot comprises a copy
 * of the tree's right flank, the modification count and the corresponding
 * key-range.
 */
public final class TABPlusStateSnapshot<Key extends Comparable<Key>, Value> {

	private final Range<Key>					keyRange;

	private final List<FlankEntry<Key, Value>>	flank;

	private final long							modCount;

	/**
	 * Creates a new TABPlusStateSnapshot instance
	 * 
	 * @param keyRange
	 * @param flank
	 */
	TABPlusStateSnapshot(Range<Key> keyRange, long modCount, List<FlankEntry<Key, Value>> flank) {
		this.keyRange = keyRange;
		this.modCount = modCount;
		this.flank = flank;
	}

	/**
	 * @return the keyRange
	 */
	public Range<Key> getKeyRange() {
		return this.keyRange;
	}

	/**
	 * @return the flank
	 */
	public List<FlankEntry<Key, Value>> getFlank() {
		return this.flank;
	}

	/**
	 * @return the modCount
	 */
	public long getModCount() {
		return this.modCount;
	}
}
