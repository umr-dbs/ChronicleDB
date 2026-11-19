package de.umr.chronicledb.index.data;

import de.umr.chronicledb.index.Index;

import java.util.Objects;

/**
 * A physical identifier for data items consisting of a block id and the item's
 * index within the block.
 */
public final class TID implements Comparable<TID> {

	private final long	blockId;

	private final int	index;

	/**
	 * Creates a new TID instance
	 * 
	 * @param blockId
	 *            The physical id of the block.
	 * @param index
	 *            The index within the block.
	 */
	public TID(long blockId, int index) {
		this.blockId = blockId;
		this.index = index;
	}

	/**
	 * @return The physical id of the block.
	 */
	public long getBlockId() {
		return this.blockId;
	}

	/**
	 * @return The index within the block.
	 */
	public int getIndex() {
		return this.index;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("%d:%d", this.blockId, this.index);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int hashCode() {
		return Objects.hash(blockId, index);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( getClass() != obj.getClass() )
			return false;
		TID other = (TID) obj;
		return this.blockId == other.blockId && this.index == other.index;
	}

	@Override
	public int compareTo(TID o) {
		int blk = Long.compare(blockId,o.blockId);
		return blk != 0 ? blk : Integer.compare(index,o.index);
	}
}
