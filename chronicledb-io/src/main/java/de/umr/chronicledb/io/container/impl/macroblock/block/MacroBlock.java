package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.nio.ByteBuffer;
import java.util.*;

import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * A MacroBlock is a fixed size block that stores several variable length
 * entries. Entries may span multiple MacroBlocks. This implementation is backed
 * by a {@link ByteBuffer}. All changes are directly written to the binary
 * representation. <br>
 * The MacroBlock consists of an optional prolog and a variable number of
 * entries. The prolog is used to store remainder of entries that did not
 * completely fit inside a previous MacroBlock. <br>
 * The basic binary layout is as follows:
 * 
 * <table>
 * <thead>
 * <tr>
 * <th>Description</th>
 * <th>Size</th>
 * </tr>
 * </thead>
 * <tr>
 * <td>Magic</td>
 * <td>byte (1 byte)</td>
 * </tr>
 * <tr>
 * <td>Prolog Size</td>
 * <td>(Int, 4 bytes)</td>
 * </tr>
 * <tr>
 * <td>Prolog ID</td>
 * <td>(Long, 8 bytes)</td>
 * </tr>
 * <tr>
 * <td>Prolog follow-up ID (for entries spanning more than 2 MacroBlocks)</td>
 * <td>(Long, 8 bytes)</td>
 * </tr>
 * <tr>
 * <td>Entry count</td>
 * <td>(Int, 4 bytes)</td>
 * </tr>
 * <tr>
 * <td>Prolog data</td>
 * <td>(${Prolog size} bytes)</td>
 * </tr>
 * <tr>
 * <td>Entries data</td>
 * <td>N/A</td>
 * </tr>
 * </tbody>
 * </table>
 * 
 * An entry looks like this:
 * <table>
 * <thead>
 * <tr>
 * <th>Description</th>
 * <th>Size</th>
 * </tr>
 * </thead><tbody>
 * <tr>
 * <td>id</td>
 * <td>(Long, 8 bytes)</td>
 * </tr>
 * <tr>
 * <td>size</td>
 * <td>(Int, 4 bytes)</td>
 * </tr>
 * <tr>
 * <td>data</td>
 * <td>(${size bytes})</td>
 * </tr>
 * </tbody>
 * </table>
 * 
 * If an entry overflows to another MacroBlock it looks like:
 * <table>
 * <thead>
 * <tr>
 * <th>Description</th>
 * <th>Size</th>
 * </tr>
 * </thead><tbody>
 * <tr>
 * <td>id</td>
 * <td>(Long, 8 bytes)</td>
 * </tr>
 * <tr>
 * <td>size in this MacroBlock (local size)</td>
 * <td>(Int, 4 bytes)</td>
 * </tr>
 * <tr>
 * <td>total size</td>
 * <td>(Int, 4 bytes)</td>
 * </tr>
 * <tr>
 * <td>follow-up id</td>
 * <td>(Long, 8 bytes)</td>
 * </tr>
 * <tr>
 * <td>data</td>
 * <td>(${local size} bytes)</td>
 * </tr>
 * </tbody>
 * </table>
 */
public final class MacroBlock implements Block {

	/**
	 * The Magic Byte value of a MacroBlock
	 */
	public static final byte		MAGIC_VALUE		= 0;

	private static final ByteBuffer	EMPTY_BUFFER	= ByteBuffer.allocate(0);

	public static boolean isMacroBlock(Block block) {
		return block.getBytes().get(0) == MAGIC_VALUE;
	}

	/**
	 * Creates a new empty MacroBlock with the given blockSize and spare space.
	 * 
	 * @param blockFactory
	 *            The factory used to create the underlying block.
	 * @param blockSize
	 *            The desired block size
	 * @param spare
	 *            The spare space in percent. Must be in the interval [0,1).
	 * @return The newly created MacroBlock
	 */
	public static MacroBlock create(BlockFactory blockFactory, int blockSize, double spare) {
		if ( blockSize <= 0 )
			throw new IllegalArgumentException(String.format("Invalid block size: %d.", blockSize));
		else if ( spare < 0.0 || spare >= 1.0 )
			throw new IllegalArgumentException(
				String.format("Invalid spare factor %f. Expected value in [0,1)", spare));

		final ByteBuffer bytes = blockFactory.create(blockSize).getBytes();
		// Set limit (i.e., handle spare space
		final int limit = (int) (blockSize - (blockSize * spare));
		bytes.limit(limit);

		if ( bytes.capacity() != blockSize )
			throw new IllegalArgumentException(String.format("Capacity of block (%d) does not match block size (%d)",
				bytes.capacity(), blockSize));

		HeaderWrapper header = new HeaderWrapper(bytes);
		header.setMagic(MAGIC_VALUE);
		header.setPrologSize(0);
		header.unsetPrologId();
		header.unsetPrologFollowUpId();
		header.setEntryCount(0);
		bytes.position(header.getEntriesStartOffset());

		return new MacroBlock(header, bytes);
	}

	/**
	 * Loads a MacroBlock from the given block of data. The resulting MacroBlock
	 * takes ownership of the given block.
	 * 
	 * @param blockSize
	 *            The expected block-size.
	 * @param data
	 *            The data of this MacroBlock.
	 * @return The loaded MacroBlock instance
	 */
	public static MacroBlock load(int blockSize, Block data) {
		ByteBuffer bytes = data.getBytes();

		HeaderWrapper header = new HeaderWrapper(bytes);

		if ( blockSize <= 0 )
			throw new IllegalArgumentException(String.format("Invalid block size: %d.", blockSize));
		else if ( data.getSize() != blockSize )
			throw new IllegalArgumentException(String.format(
				"Expected block size (%d) does not match with provided block (%d).", blockSize, data.getSize()));
		else if ( bytes.capacity() != blockSize )
			throw new IllegalArgumentException(String.format("Capacity of block (%d) does not match block size (%d)",
				bytes.capacity(), blockSize));
		else if ( header.getMagic() != MAGIC_VALUE )
			throw new IllegalArgumentException(
				String.format("Given block is not a macro block. Wrong magic byte value (expected=%d, actual=%d).",
					MAGIC_VALUE, header.getMagic()));

		return new MacroBlock(header, bytes);
	}

	private final ThreadLocal<ByteBuffer>	readBuffers		= new ThreadLocal<>() {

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
	 * The binary representation of this MacroBlock.<br>
	 * The {@link ByteBuffer#position() position} of this buffer always points
	 * the last valid byte + 1.
	 */
	private final ByteBuffer				bytes;

	/**
	 * Helper to manage the header of this MacroBlock.
	 */
	private final HeaderWrapper				header;

	/**
	 * Helper to manage the entries of this MacroBlock.
	 */
	private final EntryManager				entryManager	= new EntryManager();

	/**
	 * Creates a new MacroBlock instance
	 * 
	 * @param header
	 *            The header
	 * @param bytes
	 *            The bytes of this MacroBlock
	 */
	private MacroBlock(HeaderWrapper header, ByteBuffer bytes) {
		this.bytes = bytes;
		this.header = header;
		this.entryManager.rebuildEntryOffsets(header.getEntryCount());
	}

	private ByteBuffer getReadBuffer() {
		return readBuffers.get();
	}

	//////////////////////////////////////////////////// PROLOG ////////////////////////////////////////////////

	/**
	 * @return <code>true</code> if this MacroBlock has a prolog,
	 *         <code>false</code> otherwise.
	 */
	public boolean hasProlog() {
		return header.getPrologId().isPresent();
	}

	/**
	 * @return Information about the stored prolog.
	 */
	public Optional<MBPrologInfo> getPrologInfo() {
		OptionalLong pId = header.getPrologId();
		if ( pId.isPresent() ) {
			MBPrologInfo res = new MBPrologInfo(pId.getAsLong(), header.getPrologSize(), header.getPrologFollowUpId());
			return Optional.of(res);
		}
		else {
			return Optional.empty();
		}
	}

	/**
	 * Retrieves the stored prolog and stores it in the given buffer. As the
	 * prolog is associated with an entry in a previous MacroBlock, a check is
	 * performed if the actual id matches the given expectedId.
	 * 
	 * @param expectedId
	 *            The id of the entry the caller expects the prolog to belong
	 *            to.
	 * @param target
	 *            The buffer to store the prolog in.
	 * @return A result composed of the given buffer, and information about
	 *         potential further parts. @ throws
	 *         {@link IllegalArgumentException} If of the following cases holds:
	 *         <ul>
	 *         <li>The given expectedId is invalid (i.e., negative)</li>
	 *         <li>The given expectedId does not match the prolog's id</li>
	 *         <li>The given buffer does not have enough capacity to store the
	 *         prolog</li>
	 * 
	 *         </ul>
	 */
	public Optional<MBGetResult> getProlog(long expectedId, ByteBuffer target) {
		if ( expectedId < 0L )
			throw new IllegalArgumentException(String.format("GetProlog failed. Invalid id: %d.", expectedId));

		Optional<MBPrologInfo> check = getPrologInfo();

		// Check presence
		if ( !check.isPresent() )
			return Optional.empty();

		final MBPrologInfo info = check.get();

		if ( info.getId() != expectedId )
			throw new IllegalArgumentException(String.format(
				"GetProlog failed. Actual ID (%d) does not match expected ID (%d).", info.getId(), expectedId));
		else if ( target.remaining() < info.getSize() )
			throw new IllegalArgumentException(String.format(
				"GetProlog failed. Given byte buffer to small (%d bytes remaining) for prolog (%d bytes).",
				target.remaining(), info.getSize()));

		final int startOffset = header.getPrologStartOffset();
		ByteBuffer work = getReadBuffer().limit(startOffset + info.getSize()).position(startOffset);
		target.put(work.limit(work.position() + info.getSize()));
		MBGetResult res = info.getFollowUpId().isPresent() ? new MBGetResult(info.getId(),target,info.getFollowUpId().getAsLong()) : new MBGetResult(info.getId(),target);
		return Optional.of(res);
	}

	/**
	 * Removes the prolog information.
	 * 
	 * @return The id of the MacroBlock that contains further data for the entry
	 *         the prolog belongs to.
	 * @throws IllegalStateException
	 *             If this MacroBlock does not contain a prolog.
	 */
	public OptionalLong removeProlog() {
		// Check presence
		final MBPrologInfo info = getPrologInfo().orElseThrow(
			() -> new IllegalStateException("RemoveProlog failed. MacroBlock does not have a prolog."));

		ByteBuffer entriesBytes = copyEntries();
		header.setPrologSize(0);
		header.unsetPrologId();
		header.unsetPrologFollowUpId();
		bytes.position(header.getEntriesStartOffset());
		bytes.put(entriesBytes);
		return info.getFollowUpId();
	}

	/**
	 * @see #addProlog(long, ByteBuffer, OptionalLong)
	 */
	public MBModResult addProlog(long id, ByteBuffer data) {
		return addProlog(id, data, OptionalLong.empty());
	}

	/**
	 * Adds the prolog represented by the given buffer to this MacroBlock.
	 * 
	 * @param id
	 *            The id of the entry the data belongs to.
	 * @param data
	 *            The actual data.
	 * @param followUpId
	 *            The id of the MacroBlock where data is stored that does not
	 *            fit inside this MacroBlock.
	 * @return {@link MBModResult#SUCCESS} if the data was fully stored,
	 *         {@link MBModResult#PARTIAL} if parts of the data were stored and
	 *         the rest needs to be written to the followUpId MacroBlock, or
	 *         {@link MBModResult#INSUFFICIENT_SPACE} if the data does not fully
	 *         fit but no followUpId was given.
	 * @throws IllegalArgumentException
	 *             If one of the following cases hold:
	 *             <ul>
	 *             <li>The given id is invalid (i.e., negative)</li>
	 *             <li>The given followUpId is invalid (i.e., negative)</li>
	 *             </ul>
	 * @throws IllegalStateException
	 *             If this MacroBlock already contains a prolog.
	 */
	public MBModResult addProlog(long id, ByteBuffer data, OptionalLong followUpId) {
		if ( id < 0L ) {
			throw new IllegalArgumentException(String.format("AddProlog failed. Invalid ID: %d.", id));
		}
		else if ( followUpId.isPresent() && followUpId.getAsLong() < 0 ) {
			throw new IllegalArgumentException(String.format("AddProlog failed. Invalid FollowUpId: %s.", followUpId));
		}
		else if ( hasProlog() ) {
			throw new IllegalStateException("AddProlog failed. MacroBlock already has prolog.");
		}
		else if ( bytes.remaining() < data.remaining() && !followUpId.isPresent()) {
			return MBModResult.INSUFFICIENT_SPACE;
		}

		final ByteBuffer entriesBytes = copyEntries();

		final int oldLimit = data.limit();
		// Make it fit
		if ( data.remaining() > bytes.remaining() )
			data.limit(data.position() + bytes.remaining());

		header.setPrologSize(data.remaining());
		header.setPrologId(id);
		followUpId.ifPresentOrElse(header::setPrologFollowUpId, header::unsetPrologFollowUpId);
		bytes.position(header.getPrologStartOffset());
		bytes.put(data);
		bytes.position(header.getEntriesStartOffset());
		bytes.put(entriesBytes);

		// Restore old limit
		data.limit(oldLimit);
		return data.hasRemaining() ? MBModResult.PARTIAL : MBModResult.SUCCESS;
	}

	/**
	 * @see MacroBlock#updateProlog(long, ByteBuffer, OptionalLong)
	 */
	public MBModResult updateProlog(long expectedId, ByteBuffer data) {
		return updateProlog(expectedId, data, OptionalLong.empty());
	}

	/**
	 * Updates the prolog of this MacroBlock with the given data.
	 * 
	 * @param expectedId
	 *            The id of the entry the caller expects the prolog to belong
	 *            to.
	 * @param data
	 *            The new prolog data.
	 * @param followUpId
	 *            The followUpId. If the current prolog overflew to another
	 *            MacroBlock, the given and the current followUpIds must match.
	 *            Otherwise, the followUpId is written in case the new data does
	 *            not fully fit into this MacroBlock.
	 * @return {@link MBModResult#SUCCESS} if the data was fully stored,
	 *         {@link MBModResult#PARTIAL} if parts of the data were stored and
	 *         the rest needs to be written to the followUpId MacroBlock, or
	 *         {@link MBModResult#INSUFFICIENT_SPACE} if the data does not fully
	 *         fit but no followUpId was given.
	 * @throws IllegalArgumentException
	 *             If one of the following cases hold:
	 *             <ul>
	 *             <li>The given expectedId is invalid (i.e., negative)</li>
	 *             <li>The given followUpId is invalid (i.e., negative)</li>
	 *             <li>The given expectedId does not match the prolog's id</li>
	 *             <li>The given and actual followUpIds mismatch</li>
	 *             </ul>
	 * @throws IllegalStateException
	 *             If this MacroBlock does not contains a prolog.
	 */
	public MBModResult updateProlog(long expectedId, ByteBuffer data, OptionalLong followUpId) {
		// Illegal expected id
		if ( expectedId < 0L ) {
			throw new IllegalArgumentException(String.format("UpdateProlog failed. Invalid ID: %d.", expectedId));
		}
		// Illegal followUpId
		else if ( followUpId.isPresent() && followUpId.getAsLong() < 0 ) {
			throw new IllegalArgumentException(
				String.format("UpdateProlog failed. Invalid FollowUpId: %s.", followUpId));
		}

		// Check presence
		final MBPrologInfo info = getPrologInfo().orElseThrow(
			() -> new IllegalStateException("UpdateProlog failed. MacroBlock does not have a prolog."));

		// We have a prolog. Go on.
		final int freeSpace = bytes.remaining() + info.getSize();

		// New stuff
		final int oldLimit = data.limit();
		OptionalLong newFollowUpId;
		MBModResult result;

		// Mismatch on ids (i.e., the id of the entry that the caller expected does not match the id of the prolog)
		if ( info.getId() != expectedId ) {
			throw new IllegalArgumentException(String.format(
				"UpdateProlog failed. Actual ID (%d) does not match expected ID (%d).", info.getId(), expectedId));
		}

		// Update cases start here

		// Completely fits
		if ( freeSpace >= data.remaining() ) {
			// Previously had a follow up block, compare with given follow-up id
			if ( info.getFollowUpId().isPresent() && !info.getFollowUpId().equals(followUpId) ) {
				throw new IllegalArgumentException(
					String.format("UpdateProlog failed. FollowUp ID clash. Current: (%s), provided (%s).",
						info.getFollowUpId(), followUpId));
			}
			// Otherwise, either there was no follow-up set and none provided, or they match
			// --> Update is valid
			newFollowUpId = OptionalLong.empty();
			result = MBModResult.SUCCESS;
		}
		// Data spans to follow-up block
		else {
			// Check that follow-up ids match or none was present before
			if ( info.getFollowUpId().isPresent() && !info.getFollowUpId().equals(followUpId) ) {
				throw new IllegalArgumentException(
					String.format("UpdateProlog failed. FollowUp ID clash. Current: (%s), provided (%s).",
						info.getFollowUpId(), followUpId));
			}
			// If no follow-up was set and none is given return insufficient space
			else if ( !info.getFollowUpId().isPresent() && !followUpId.isPresent()) {
				return MBModResult.INSUFFICIENT_SPACE;
			}
			// Otherwise, either follow-up ids match or we had no follow-up, but received a valid id.
			// --> Update is valid
			newFollowUpId = followUpId;
			result = MBModResult.PARTIAL;
			data.limit(data.position() + freeSpace);
		}

		ByteBuffer entriesBytes = copyEntries();
		header.setPrologSize(data.remaining());
		header.setPrologId(info.getId());
		newFollowUpId.ifPresentOrElse(header::setPrologFollowUpId, header::unsetPrologFollowUpId);
		bytes.position(header.getPrologStartOffset());
		bytes.put(data);
		bytes.position(header.getEntriesStartOffset());
		bytes.put(entriesBytes);

		// Restore old limit
		data.limit(oldLimit);
		return result;
	}

	/**
	 * @return A copy of the entries of this MacroBlock
	 */
	private ByteBuffer copyEntries() {
		if ( entryManager.getEntryCount() > 0 ) {
			ByteBuffer work = getReadBuffer().limit(bytes.position()).position(header.getEntriesStartOffset());
			return ByteBuffer.allocate(work.remaining()).put(work).flip();
		}
		else {
			return EMPTY_BUFFER;
		}
	}

	//////////////////////////////////////////////////// Entries //////////////////////////////////////////////////

	/**
	 * @param data
	 *            The data to check.
	 * @return <code>true</code> if the given data completely fits into this
	 *         MacroBlock, <code>false</code> otherwise.
	 */
	public boolean fits(ByteBuffer data) {
		final int entrySize = data.remaining() + RegularEntryWrapper.HEADER_SIZE;
		return bytes.remaining() >= entrySize;
	}

	/**
	 * @return <code>true</code> if the given data partly fits into this
	 *         MacroBlock, <code>false</code> otherwise.
	 */
	public boolean fitsPartially() {
		return !entryManager.containsPartialEntry() && bytes.remaining() > PartialEntryWrapper.HEADER_SIZE;
	}

	/**
	 * Retrieves information about the entry with the id.
	 * 
	 * @param id
	 *            The id of the entry to inspect
	 * @return Information about the entry with the given id.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative)
	 */
	public Optional<MBEntryInfo> getEntryInfo(long id) {
		if ( id < 0L )
			throw new IllegalArgumentException(String.format("GetEntryInfo failed. Invalid ID: %d.", id));

		Optional<EntryWrapper> check = getEntryWrapper(id);

		if ( check.isPresent() && check.get().isPartial() ) {
			PartialEntryWrapper pew = (PartialEntryWrapper) check.get();
			return Optional.of(new MBEntryInfo(toPartialId(pew.getId()), pew.getSize(), pew.getLocalSize(),
				pew.getFollowUpId()));
		}
		else return check.map(entryWrapper -> new MBEntryInfo(id, entryWrapper.getSize()));
	}

	/**
	 * Retrieves the entry stored with the given id.
	 * 
	 * @param id
	 *            The id of the entry to retrieve.
	 * @param copy
	 *            If <code>true</code> the bytes of the corresponding entry are
	 *            copied to the result in any case. Otherwise, the resulting
	 *            bytes are allowed to be a direct reference into this
	 *            macro-block.
	 * @return The entry stored with the given id.
	 * @throws IllegalArgumentException
	 *             The given id is invalid (i.e., negative)
	 */
	public Optional<MBGetResult> getEntry(long id, boolean copy) {
		if ( id < 0L )
			throw new IllegalArgumentException(String.format("GetEntry failed. Invalid ID: %d.", id));

		Optional<EntryWrapper> check = getEntryWrapper(id);
		if ( check.isPresent() && check.get().isPartial() ) {
			PartialEntryWrapper pew = (PartialEntryWrapper) check.get();
			return Optional
				.of(new MBGetResult(toPartialId(pew.getId()), pew.getData(copy), pew.getFollowUpId()));
		}
		else return check.map(entryWrapper -> new MBGetResult(entryWrapper.getId(), entryWrapper.getData(copy)));
	}

	/**
	 * @see #addEntry(long, ByteBuffer, OptionalLong)
	 */
	public MBModResult addEntry(long id, ByteBuffer data) {
		return addEntry(id, data, OptionalLong.empty());
	}

	/**
	 * Stores the entry with the given id and data in this MacroBlock.
	 * 
	 * @param id
	 *            The id of the entry to store
	 * @param data
	 *            The data to store
	 * @param followUpId
	 *            The id of the MacroBlock where data is stored that does not
	 *            fit inside this MacroBlock.
	 * @return {@link MBModResult#SUCCESS} if the data was fully stored,
	 *         {@link MBModResult#PARTIAL} if parts of the data were stored and
	 *         the rest needs to be written to the followUpId MacroBlock, or
	 *         {@link MBModResult#INSUFFICIENT_SPACE} if the data does not fully
	 *         fit but no followUpId was given.
	 * @throws IllegalArgumentException
	 *             If one of the following cases hold:
	 *             <ul>
	 *             <li>The given id is invalid (i.e., negative)</li>
	 *             <li>The given followUpId is invalid (i.e., negative)</li>
	 *             </ul>
	 * @throws IllegalStateException
	 *             If this MacroBlock already contains an entry for the given
	 *             id.
	 */
	public MBModResult addEntry(long id, ByteBuffer data, OptionalLong followUpId) {
		if ( id < 0L ) {
			throw new IllegalArgumentException(String.format("AddEntry failed. Invalid ID: %d.", id));
		}
		// Invalid follow-up id
		else if ( followUpId.isPresent() && followUpId.getAsLong() < 0 ) {
			throw new IllegalArgumentException(String.format("AddEntry failed. Invalid FollowUpId: %s.", followUpId));
		}
		// Entry already present
		else if ( containsEntry(id) ) {
			throw new IllegalStateException(String.format("AddEntry failed. Duplicate ID: %d.", id));
		}
		// Would fit partially, but no follow-up id given
		else if ( !followUpId.isPresent() && !fits(data) ) {
			return MBModResult.INSUFFICIENT_SPACE;
		}
		// not even fits partially but follow-up id is present
		// This also covers the case that we have a partial entry
		else if ( followUpId.isPresent() && !fitsPartially() ) {
			return MBModResult.INSUFFICIENT_SPACE;
		}

		// Fully fits
		if ( fits(data) ) {
			int offset = bytes.position();
			ByteBuffer partialData = EMPTY_BUFFER;
			OptionalInt partialOffset = entryManager.getPartialEntryOffset();
			if ( partialOffset.isPresent() ) {
				offset = partialOffset.getAsInt();
				ByteBuffer view = bytes.duplicate().position(offset).limit(bytes.position());
				partialData = ByteBuffer.allocate(view.remaining());
				partialData.put(view).flip();
			}
			// Add entry
			header.setEntryCount(header.getEntryCount() + 1);
			RegularEntryWrapper rew = new RegularEntryWrapper(offset);
			rew.setId(id);
			rew.setSize(data.remaining());
			bytes.position(rew.getDataStartOffset());
			bytes.put(data);

			if ( partialData.hasRemaining() ) {
				bytes.put(partialData);
				entryManager.rebuildEntryOffsets(header.getEntryCount());
			}
			else {
				entryManager.add(id, offset);
			}
			return MBModResult.SUCCESS;
		}
		// Partially fits
		else {
			final int offset = bytes.position();
			entryManager.add(toPartialId(id), offset);
			header.setEntryCount(entryManager.getEntryCount());
			PartialEntryWrapper pew = new PartialEntryWrapper(offset);

			int totalSize = data.remaining();
			int localSize = bytes.remaining() - PartialEntryWrapper.HEADER_SIZE;

			pew.setId(toPartialId(id));
			pew.setLocalSize(localSize);
			pew.setSize(totalSize);
			pew.setFollowUpId(followUpId.orElseThrow());

			/// There must be a better way for this.
			int oldLimit = data.limit();
			data.limit(data.position() + localSize);
			bytes.position(pew.getDataStartOffset());
			bytes.put(data);
			data.limit(oldLimit);
			return MBModResult.PARTIAL;
		}
	}

	/**
	 * Removes the entry with the given id
	 * 
	 * @param id
	 *            The id of the entry to remove
	 * @return The follow-up id, if this entry overflew to another MacroBlock.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative)
	 * @throws IllegalStateException
	 *             If this MacroBlock does not contain an entry for the given
	 *             id.
	 * 
	 */
	public OptionalLong removeEntry(long id) {
		if ( id < 0L )
			throw new IllegalArgumentException(String.format("RemoveEntry failed. Invalid ID: %d.", id));

		final EntryWrapper entry = getEntryWrapper(id)
			.orElseThrow(() -> new IllegalStateException(String.format("RemoveEntry failed. Unknown ID: %d.", id)));

		if ( entry.isPartial() ) {
			header.setEntryCount(getEntryCount() - 1);
			entryManager.remove(toPartialId(id));
			OptionalLong followUpId = OptionalLong.of(((PartialEntryWrapper) entry).getFollowUpId());
			// Partial entries are always stored at the end of the buffer.
			// Simple move position
			bytes.position(entry.offset);
			return followUpId;
		}
		else {
			header.setEntryCount(getEntryCount() - 1);
			ByteBuffer slice = bytes.duplicate().limit(bytes.position())
				.position(entry.getDataStartOffset() + entry.getSize());
			ByteBuffer tmp = ByteBuffer.allocate(slice.remaining());
			tmp.put(slice).flip();
			bytes.position(entry.offset);
			bytes.put(tmp);
			entryManager.rebuildEntryOffsets(header.getEntryCount());
			return OptionalLong.empty();
		}
	}

	/**
	 * @see #updateEntry(long, ByteBuffer, OptionalLong)
	 */
	public MBModResult updateEntry(long id, ByteBuffer data) {
		return updateEntry(id, data, OptionalLong.empty());
	}

	/**
	 * Update the entry with the given id with the given data.
	 * 
	 * @param id
	 *            The id of the entry to update.
	 * @param data
	 *            The new data.
	 * @param followUpId
	 *            The followUpId. If the current prolog overflew to another
	 *            MacroBlock, the given and the current followUpIds must match.
	 *            Otherwise, the followUpId is written in case the new data does
	 *            not fully fit into this MacroBlock.
	 * @return {@link MBModResult#SUCCESS} if the data was fully stored,
	 *         {@link MBModResult#PARTIAL} if parts of the data were stored and
	 *         the rest needs to be written to the followUpId MacroBlock, or
	 *         {@link MBModResult#INSUFFICIENT_SPACE} if the data does not fully
	 *         fit but no followUpId was given.
	 * @throws IllegalArgumentException
	 *             If one of the following cases hold:
	 *             <ul>
	 *             <li>The given id is invalid (i.e., negative)</li>
	 *             <li>The given followUpId is invalid (i.e., negative)</li>
	 *             <li>The given and actual followUpIds mismatch</li>
	 *             </ul>
	 * @throws IllegalStateException
	 *             If this MacroBlock does not contains an entry for the given
	 *             id.
	 */
	public MBModResult updateEntry(long id, ByteBuffer data, OptionalLong followUpId) {
		// Invalid id
		if ( id < 0L ) {
			throw new IllegalArgumentException(String.format("UpdateEntry failed. Invalid ID: %d.", id));
		}
		// Invalid follow-up id
		else if ( followUpId.isPresent() && followUpId.getAsLong() < 0 ) {
			throw new IllegalArgumentException(
				String.format("UpdateEntry failed. Invalid follow-up ID: %s.", followUpId));
		}

		final EntryWrapper entry = getEntryWrapper(id)
			.orElseThrow(() -> new IllegalStateException(String.format("UpdateEntry failed. Unknown ID: %d.", id)));

		if ( entry.isPartial() ) {
			PartialEntryWrapper pew = (PartialEntryWrapper) entry;
			if ( !followUpId.isPresent() || followUpId.getAsLong() != pew.getFollowUpId() ) {
				throw new IllegalArgumentException(
					String.format("UpdateEntry failed. FollowUp ID clash. Current: (%s), provided (%s).",
						pew.getFollowUpId(), followUpId));
			}

			final int totalSize = data.remaining();

			// Stays partial
			if ( data.remaining() > pew.getLocalSize() + bytes.remaining() ) {
				final int oldLimit = data.limit();
				data.limit(data.position() + pew.getLocalSize() + bytes.remaining());
				pew.setSize(totalSize);
				pew.setLocalSize(data.remaining());
				bytes.position(pew.getDataStartOffset());
				bytes.put(data);
				data.limit(oldLimit);
				return MBModResult.PARTIAL;
			}
			// Turns into regular
			else {
				RegularEntryWrapper rew = new RegularEntryWrapper(pew.offset);
				entryManager.remove(toPartialId(id));
				entryManager.add(id, pew.offset);
				rew.setId(id);
				rew.setSize(totalSize);
				bytes.position(rew.getDataStartOffset());
				bytes.put(data);
				return MBModResult.SUCCESS;
			}
		}
		else {
			if ( data.remaining() <= entry.getSize() + bytes.remaining() ) {
				RegularEntryWrapper rew = (RegularEntryWrapper) entry;
				ByteBuffer slice = bytes.duplicate().limit(bytes.position())
					.position(rew.getDataStartOffset() + rew.getSize());
				ByteBuffer tmp = ByteBuffer.allocate(slice.remaining());
				tmp.put(slice).flip();
				rew.setSize(data.remaining());
				bytes.position(rew.getDataStartOffset());
				bytes.put(data);
				bytes.put(tmp);
				entryManager.rebuildEntryOffsets(header.getEntryCount());
				return MBModResult.SUCCESS;
			}
			else {
				return MBModResult.INSUFFICIENT_SPACE;
			}

		}
	}

	/**
	 * Returns a helper to manager the header information of an entry.
	 * 
	 * @param id
	 *            The id of the entry to manage.
	 * @return The helper.
	 */
	private Optional<EntryWrapper> getEntryWrapper(long id) {
		Optional<Integer> offset = entryManager.getEntryOffset(id);
		if ( offset.isPresent() ) {
			return Optional.of(new RegularEntryWrapper(offset.get()));
		}
		offset = entryManager.getEntryOffset(toPartialId(id));
		return offset.map(PartialEntryWrapper::new);
	}

	//////////////////////////////////////////////////// AUX ///////////////////////////////////////////////////
	/**
	 * @return The number of entries stored in this MacroBlock.
	 */
	public int getEntryCount() {
		return entryManager.getEntryCount();
	}

	/**
	 * @param id
	 *            The id to check
	 * @return <code>true</code> if this MacroBlock contains an entry for the
	 *         given id, <code>false</code> otherwise.
	 */
	public boolean containsEntry(long id) {
		return entryManager.containsEntry(id) || entryManager.containsEntry(toPartialId(id));
	}

	/**
	 * Allows to use the reserved spare space, i.e. sets it to 0.
	 */
	public void discardSpare() {
		bytes.limit(bytes.capacity());
	}

	/**
	 * @return The number of bytes remaining in this MacroBlock.
	 */
	public int getRemainingCapacity() {
		return bytes.remaining();
	}

	/**
	 * @return Information about the data stored in this MacroBlock.
	 */
	public MBInfo getInfo() {
		List<MBEntryInfo> infos = new ArrayList<>();

		for (long id : entryManager.orderedIds) {
			if ( id < 0L )
				id = toPartialId(id);
			infos.add(getEntryInfo(id).orElseThrow());
		}
		// Ascending ids
		infos.sort(Comparator.comparingLong(MBEntryInfo::getId));
		return new MBInfo(infos, getPrologInfo().orElse(null));
	}

	/**
	 * Partial ids are stored as negative number. This method turns an id into
	 * its partial representation.
	 * 
	 * @param id
	 *            The id to transform.
	 * @return The partial representation of the given id.
	 */
	private long toPartialId(long id) {
		return (-id) - 1;
	}

	////////////////////////////////////////////// BLOCK INTERFACE /////////////////////////////////////////////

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
		return bytes.duplicate().rewind().limit(bytes.capacity()).order(bytes.order());
	}

	///////////////////////////////////////////// HELPER CLASSES /////////////////////////////////////////////

	static class HeaderWrapper {

		private static final long	INVALID_ID					= Long.MIN_VALUE;

		private static final int	OFFSET_MAGIC				= 0;
		private static final int	OFFSET_PROLOG_SIZE			= OFFSET_MAGIC + Byte.BYTES;

		private static final int 	OFFSET_PROLOG_ID 			= OFFSET_PROLOG_SIZE + Integer.BYTES;
		private static final int	OFFSET_PROLOG_FOLLOW_UP_ID	= OFFSET_PROLOG_ID + Long.BYTES;

		private static final int	OFFSET_ENTRY_COUNT			= OFFSET_PROLOG_FOLLOW_UP_ID + Long.BYTES;
		private static final int	OFFSET_DATA_START			= OFFSET_ENTRY_COUNT + Integer.BYTES;

		private final ByteBuffer	bytes;

		/**
		 * Creates a new Header instance
		 * 
		 * @param bytes The underlying byte-buffer
		 */
		public HeaderWrapper(ByteBuffer bytes) {
			this.bytes = bytes;
		}

		byte getMagic() {
			return bytes.get(OFFSET_MAGIC);
		}

		int getPrologSize() {
			return bytes.getInt(OFFSET_PROLOG_SIZE);
		}

		OptionalLong getPrologId() {
			long id = bytes.getLong(OFFSET_PROLOG_ID);
			return id == INVALID_ID ? OptionalLong.empty() : OptionalLong.of(id);
		}

		OptionalLong getPrologFollowUpId() {
			long id = bytes.getLong(OFFSET_PROLOG_FOLLOW_UP_ID);
			return id == INVALID_ID ? OptionalLong.empty() : OptionalLong.of(id);
		}

		int getEntryCount() {
			return bytes.getInt(OFFSET_ENTRY_COUNT);
		}

		@SuppressWarnings("SameParameterValue")
		void setMagic(byte value) {
			bytes.put(OFFSET_MAGIC, value);
		}

		void setPrologSize(int size) {
			bytes.putInt(OFFSET_PROLOG_SIZE, size);
		}

		void setPrologId(long id) {
			bytes.putLong(OFFSET_PROLOG_ID, id);
		}

		void unsetPrologId() {
			bytes.putLong(OFFSET_PROLOG_ID, INVALID_ID);
		}

		void setPrologFollowUpId(long id) {
			bytes.putLong(OFFSET_PROLOG_FOLLOW_UP_ID, id);
		}

		void unsetPrologFollowUpId() {
			bytes.putLong(OFFSET_PROLOG_FOLLOW_UP_ID, INVALID_ID);
		}

		void setEntryCount(int count) {
			bytes.putInt(OFFSET_ENTRY_COUNT, count);
		}

		int getPrologStartOffset() {
			return OFFSET_DATA_START;
		}

		int getEntriesStartOffset() {
			return getPrologStartOffset() + getPrologSize();
		}
	}

	abstract class EntryWrapper {

		static final int	OFFSET_ID	= 0;

		final int			offset;

		/**
		 * Creates a new EntryWrapper instance
		 * 
		 * @param offset The offset at which the entry starts.
		 */
		EntryWrapper(int offset) {
			this.offset = offset;
		}

		long getId() {
			return bytes.getLong(offset + OFFSET_ID);
		}

		void setId(long id) {
			bytes.putLong(offset + OFFSET_ID, id);
		}

		abstract boolean isPartial();

		abstract int getSize();

		abstract int getDataStartOffset();

		abstract ByteBuffer getData(boolean copy);
	}

	class RegularEntryWrapper extends EntryWrapper {

		private static final int	OFFSET_SIZE	= OFFSET_ID + Long.BYTES;

		private static final int	OFFSET_DATA	= OFFSET_SIZE + Integer.BYTES;

		static final int			HEADER_SIZE	= OFFSET_DATA;

		/**
		 * Creates a new RegularEntryWrapper instance
		 * 
		 * @param offset The offset at which the entry starts.
		 */
		RegularEntryWrapper(int offset) {
			super(offset);
		}

		int getSize() {
			return bytes.getInt(offset + OFFSET_SIZE);
		}

		void setSize(int size) {
			bytes.putInt(offset + OFFSET_SIZE, size);
		}

		int getDataStartOffset() {
			return offset + OFFSET_DATA;
		}

		@Override
		ByteBuffer getData(boolean copy) {
			final int size = getSize();

			// 
			ByteBuffer reference = getReadBuffer().limit(offset + OFFSET_DATA + size).position(offset + OFFSET_DATA);
			if ( copy ) {
				ByteBuffer result = ByteBuffer.allocate(size).order(reference.order());
				return result.put(reference);

			}
			else {
				return reference.slice().position(size).order(reference.order());
			}
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		boolean isPartial() {
			return false;
		}
	}

	class PartialEntryWrapper extends EntryWrapper {

		private static final int	OFFSET_LOCAL_SIZE	= OFFSET_ID + Long.BYTES;

		private static final int	OFFSET_TOTAL_SIZE	= OFFSET_LOCAL_SIZE + Integer.BYTES;

		private static final int	OFFSET_FOLLOW_UP_ID	= OFFSET_TOTAL_SIZE + Integer.BYTES;

		private static final int	OFFSET_DATA			= OFFSET_FOLLOW_UP_ID + Long.BYTES;

		static final int			HEADER_SIZE			= OFFSET_DATA;

		/**
		 * Creates a new RegularEntryWrapper instance
		 * 
		 * @param offset The offset at which the entry starts.
		 */
		PartialEntryWrapper(int offset) {
			super(offset);
		}

		int getLocalSize() {
			return bytes.getInt(offset + OFFSET_LOCAL_SIZE);
		}

		void setLocalSize(int localSize) {
			bytes.putInt(offset + OFFSET_LOCAL_SIZE, localSize);
		}

		int getSize() {
			return bytes.getInt(offset + OFFSET_TOTAL_SIZE);
		}

		void setSize(int size) {
			bytes.putInt(offset + OFFSET_TOTAL_SIZE, size);
		}

		long getFollowUpId() {
			return bytes.getLong(offset + OFFSET_FOLLOW_UP_ID);
		}

		void setFollowUpId(long id) {
			bytes.putLong(offset + OFFSET_FOLLOW_UP_ID, id);
		}

		int getDataStartOffset() {
			return offset + OFFSET_DATA;
		}

		@Override
		ByteBuffer getData(boolean copy) {
			// Copy has no relevance here, since the entry is spread
			// across multiple macro blocks. Hence, we always copy
			// the data

			final int localSize = getLocalSize();
			final int totalSize = getSize();

			final int begin = offset + OFFSET_DATA;
			final int end = begin + localSize;

			// Create a buffer that can hold the full entry

			ByteBuffer reference = getReadBuffer().limit(end).position(begin);
			ByteBuffer result = ByteBuffer.allocate(totalSize).order(reference.order());
			return result.put(reference);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		boolean isPartial() {
			return true;
		}
	}

	//////////////////////////////////////// ENTRY MANAGEMENT ////////////////////////////////

	private class EntryManager {

		private final Map<Long, Integer>	offsetMap	= new HashMap<>();
		private final Deque<Long>			orderedIds	= new ArrayDeque<>();

		void add(long id, int offset) {
			offsetMap.put(id, offset - header.getEntriesStartOffset());
			orderedIds.add(id);
		}

		void remove(long id) {
			offsetMap.remove(id);
			orderedIds.remove(id);
		}

		int getEntryCount() {
			return orderedIds.size();
		}

		Optional<Integer> getEntryOffset(long id) {
			Integer relativeOffset = offsetMap.get(id);
			if ( relativeOffset != null )
				return Optional.of(relativeOffset + header.getEntriesStartOffset());
			else
				return Optional.empty();
		}

		boolean containsEntry(long id) {
			return offsetMap.containsKey(id);
		}

		boolean containsPartialEntry() {
			return !orderedIds.isEmpty() && orderedIds.peekLast() < 0;
		}

		OptionalInt getPartialEntryOffset() {
			if ( orderedIds.isEmpty() )
				return OptionalInt.empty();
			else if ( orderedIds.peekLast() >= 0 )
				return OptionalInt.empty();
			else
				return OptionalInt.of(offsetMap.get(orderedIds.peekLast()) + header.getEntriesStartOffset());
		}

		private void rebuildEntryOffsets(final int entryCount) {
			offsetMap.clear();
			orderedIds.clear();
			// Seek to start of entries
			bytes.position(header.getEntriesStartOffset());

			for (int i = 0; i < entryCount; i++) {
				final int offset = bytes.position();
				final long id = bytes.getLong(offset + EntryWrapper.OFFSET_ID);
				final int size = bytes.getInt(
					offset + (id < 0 ? PartialEntryWrapper.OFFSET_LOCAL_SIZE : RegularEntryWrapper.OFFSET_SIZE));

				add(id, offset);

				// Weak consistency check
				if ( id < 0 && (i + 1) < entryCount )
					throw new IllegalStateException(
						String.format("MacroBlock is corrupted. Expected %d entries, found overflow entry at %d.",
							entryCount, i));

				// Another weak consistency check
				if ( size < 0 || size > bytes.remaining() )
					throw new IllegalStateException(
						String.format("MacroBlock is corrupted. Read entry size of %d, remaining bytes %d.", size,
							bytes.remaining()));

				// Skip to the end
				if ( id < 0 )
					bytes.position(bytes.position() + size + PartialEntryWrapper.HEADER_SIZE);
				else
					bytes.position(bytes.position() + size + RegularEntryWrapper.HEADER_SIZE);
			}
		}
	}
}
