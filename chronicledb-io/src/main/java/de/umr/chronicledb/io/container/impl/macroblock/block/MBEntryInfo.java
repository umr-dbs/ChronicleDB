package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.util.OptionalLong;

/**
 * Holds meta-information about an entry stored in a {@link MacroBlock}.
 */
public final class MBEntryInfo {

	private final long			id;
	private final int			size;
	private final int			localSize;
	private final OptionalLong	followUpId;

	/**
	 * Creates a new EntryInfo.
	 *
	 * @param id
	 *            The id of the entry.
	 * @param size
	 *            The total size of the entry in bytes.
	 */
	MBEntryInfo(long id, int size) {
		this.id = id;
		this.size = this.localSize = size;
		this.followUpId = OptionalLong.empty();
	}

	/**
	 * Creates a new EntryInfo.
	 * 
	 * @param id
	 *            The id of the entry.
	 * @param size
	 *            The total size of the entry in bytes.
	 * @param localSize
	 *            The number of bytes stored in the current {@link MacroBlock}.
	 * @param followUpId
	 *            The id of the {@link MacroBlock} holding the remaining data of
	 *            this entry.
	 */
	MBEntryInfo(long id, int size, int localSize, long followUpId) {
		this.id = id;
		this.size = size;
		this.localSize = localSize;
		this.followUpId = OptionalLong.of(followUpId);
	}

	/**
	 * @return <code>true</code> if this some of this entry's bytes are stored
	 *         in another {@link MacroBlock} (cf. {@link #getFollowUpId()}),
	 *         <code>false</code> otherwise.
	 */
	public boolean isPartialEntry() {
		return followUpId.isPresent();
	}

	/**
	 * @return The id of the entry.
	 */
	public long getId() {
		return this.id;
	}

	/**
	 * @return The id of the {@link MacroBlock} holding the remaining data of
	 *         this entry.
	 */
	public OptionalLong getFollowUpId() {
		return followUpId;
	}

	/**
	 * @return The total size of the entry in bytes.
	 */
	public int getSize() {
		return this.size;
	}

	/**
	 * @return The number of bytes stored in the current {@link MacroBlock}.
	 */
	public int getLocalSize() {
		return this.localSize;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("EntryInfo [id=%d, size=%d, localSize=%d, followUpId=%s]", this.id, this.size,
			this.localSize, this.followUpId);
	}
}