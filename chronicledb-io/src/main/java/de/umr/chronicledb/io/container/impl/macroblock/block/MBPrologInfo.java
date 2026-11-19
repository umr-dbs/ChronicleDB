package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.util.OptionalLong;

/**
 * Holds meta-information about an entry stored in a {@link MacroBlock}.
 */
public final class MBPrologInfo {

	private final long			id;
	private final int			size;
	private final OptionalLong	followUpId;

	/**
	 * Creates a new PrologInfo.
	 * 
	 * @param id
	 *            The id of the entry this prolog's data belongs to.
	 * @param size
	 *            The size of the data in bytes.
	 * @param followUpId
	 *            The id of the {@link MacroBlock} holding the remaining data of
	 *            this entry.
	 */
	MBPrologInfo(long id, int size, OptionalLong followUpId) {
		this.id = id;
		this.size = size;
		this.followUpId = followUpId;
	}

	/**
	 * @return The id of the entry this prolog's data belongs to.
	 */
	public long getId() {
		return this.id;
	}

	/**
	 * @return The number size of this prolog in bytes.
	 */
	public int getSize() {
		return this.size;
	}

	/**
	 * @return The id of the {@link MacroBlock} holding the remaining data of
	 *         the entry.
	 */
	public OptionalLong getFollowUpId() {
		return followUpId;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("PrologInfo [id=%d, size=%d, followUpId=%s]", this.id,
			this.size, this.followUpId);
	}
}