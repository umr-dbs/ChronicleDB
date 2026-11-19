package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.nio.ByteBuffer;
import java.util.OptionalLong;

/**
 * Represents the result of a get-operation on a {@link MacroBlock}
 * ({@link MacroBlock#getEntry(long, boolean)},
 * {@link MacroBlock#getProlog(long, ByteBuffer)}). The result provides the
 * stored data and some additional information.
 */
public final class MBGetResult {

	private final long			id;
	private final ByteBuffer	data;
	private final OptionalLong	followUpId;

	/**
	 * Creates a new GetResult instance
	 *
	 * @param id
	 *            The id of the entry.
	 * @param data
	 *            The buffer containing the entry data. After retrieval, of a
	 *            complete entry, the buffer should have no remaining bytes, and
	 *            must be {@link ByteBuffer#flip() flipped} to read the
	 *            contents.
	 */
	MBGetResult(long id, ByteBuffer data) {
		this.id = id;
		this.data = data;
		this.followUpId = OptionalLong.empty();
	}

	/**
	 * Creates a new GetResult instance
	 * 
	 * @param id
	 *            The id of the entry.
	 * @param data
	 *            The buffer containing the entry data. After retrieval, of a
	 *            complete entry, the buffer should have no remaining bytes, and
	 *            must be {@link ByteBuffer#flip() flipped} to read the
	 *            contents.
	 * @param followUpId
	 *            The id of the {@link MacroBlock} holding the remaining data of
	 *            this entry.
	 */
	MBGetResult(long id, ByteBuffer data, long followUpId) {
		this.id = id;
		this.data = data;
		this.followUpId = OptionalLong.of(followUpId);
	}

	/**
	 * @return The id of the fetched entry.
	 */
	public long getId() {
		return id;
	}

	/**
	 * @return The buffer containing the entry data. After retrieval, of a
	 *         complete entry, the buffer should have no remaining bytes, and
	 *         must be {@link ByteBuffer#flip() flipped} to read the contents.
	 */
	public ByteBuffer getData() {
		return data;
	}

	/**
	 * @return <code>true</code> if {@link #getData()} contains a partial entry
	 *         (cf. {@link #getFollowUpId()}, <code>false</code> otherwise.
	 */
	public boolean isPartial() {
		return followUpId.isPresent();
	}

	/**
	 * @return The id of the {@link MacroBlock} that contains the remaining data
	 *         of this entry.
	 */
	public OptionalLong getFollowUpId() {
		return followUpId;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("ReadResult [id: %d, bytes: %d, missing: %d, followUpId: %s]", id, data.position(),
			data.remaining(), followUpId);
	}
}