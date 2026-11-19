package de.umr.chronicledb.io.container.impl.macroblock;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBEntryInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBGetResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBModResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBPrologInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.head.Head;
import de.umr.chronicledb.io.container.impl.macroblock.head.HeadFactory;
import de.umr.chronicledb.io.container.impl.macroblock.translation.AddressTranslationLayer;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.InMemoryAddressTranslation;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.TreeAddressTranslation;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import de.umr.chronicledb.io.util.IOUtil;

/**
 * This container manages {@link Block blocks} of variable size. Therefore,
 * blocks are stored in so-called {@link MacroBlock MacroBlocks}.
 * {@link MacroBlock MacroBlocks} have a fixed size and are dense by default.
 * That is, a block added to this container may be spread across multiple
 * {@link MacroBlock MacroBlocks}.
 * <p>
 * In order to retrieve blocks efficiently, this container manages a mapping
 * from logical block ids to their corresponding MacroBlock ids. This mapping is
 * stored interleaved with the data blocks, which allows for a sequential write
 * pattern in append-only scenarios.
 */
public abstract class AbstractMacroBlockContainer implements Container, VariableBlockSize {

	public enum AddressTranslationType {
		/**
		 * Stores the address translation information interleaved with the
		 * container data. This allows fast open and recover operations and is
		 * the default option.
		 */
		PERSISTENT,
		/**
		 * Keeps the address translation solely in main memory, and thus is
		 * slightly faster than {@link #PERSISTENT}. However, reopening and
		 * recovering the container requires a full data-scan.
		 */
		MAIN_MEMORY
	}

	private static final Logger				log			= LogManager.getLogger();

	private final Path						dir;

	private final String					name;

	private final Path						dataFile;

	private final boolean					copyOnGet;

	private final AtomicLong				blockSequence;

	private final BlockFactory				blockFactory;

	private final RawBlockIO				ioLayer;

	private final WriteSequentializer		sequentializer;

	private final Buffer<Long, MacroBlock>	buffer;

	private final AddressTranslationLayer	translation;

	private final Head						head;

	private final Object					closeLock	= new Object();

	private volatile boolean				closed;

	/**
	 * Creates a new MacroBlockContainer instance
	 * 
	 * @param directory
	 *            The directory to store the container in.
	 * @param name
	 *            The name of the container.
	 * @param macroBlockSize
	 *            The size of the {@link MacroBlock MacroBlocks}.
	 * @param directIO
	 *            <code>true</code> if for direct I/O, <code>false</code>
	 *            otherwise.
	 * @param bufferSize
	 *            The size of the {@link MacroBlock} buffer in number of
	 *            elements.
	 * @param spare
	 *            The spare space to reserve inside {@link MacroBlock
	 *            MacroBlocks} for subsequent updates in percent.
	 * @param copyOnGet
	 *            If <code>false</code>, the bytes of the {@link Block blocks}
	 *            returned via {@link #get(long)} may be a direct reference into
	 *            the corresponding {@link MacroBlock}. Otherwise those bytes
	 *            are always copied into a dedicated buffer.
	 * @param blockFactory
	 *            The block factory to use.
	 * @param bufferFactory
	 *            The factory to create buffers with.
	 * @param headFactory
	 *            The factory for the container head.
	 * @param addressTranslationType
	 *            The type of address translation to use. See
	 *            {@link AddressTranslationType} for details.
	 * @throws IOException
	 *             On any error opening this container.
	 */
	protected AbstractMacroBlockContainer(Path directory, String name, int macroBlockSize, boolean directIO,
		int bufferSize, int translationBufferSize, float spare, boolean copyOnGet, BlockFactory blockFactory,
		BufferFactory bufferFactory, HeadFactory headFactory, AddressTranslationType addressTranslationType)
		throws IOException {
		this.dir = directory;
		this.name = name;
		this.copyOnGet = copyOnGet;
		this.blockFactory = blockFactory;

		log.info("Opening MacroBlockContainer at {}. BlockSize: {}, directIO: {}", directory, macroBlockSize, directIO);

		if ( !Files.isDirectory(dir) ) {
			log.info("Creating container directory at {}.", directory);
			Files.createDirectories(dir);
		}

		this.dataFile = directory.resolve(name + ".mbc");
		this.ioLayer = new FileChannelBlockIO(dataFile, macroBlockSize, directIO);

		try {
			this.blockSequence = new AtomicLong(ioLayer.getNumberOfBlocks() - 1);
			this.sequentializer = new WriteSequentializer(ioLayer, blockFactory);
			this.translation = createTranslationLayer(addressTranslationType, ioLayer, blockFactory,
				sequentializer.getTranslationBlockBackend(), bufferFactory, translationBufferSize);
			this.buffer = bufferFactory.create(bufferSize, sequentializer.getMacroBlockBackend());

			// Backend for the head implementation
			final HeadFactory.HeadBackend headBackend = new HeadFactory.HeadBackend() {

				@Override
				public Managed<Long, MacroBlock> nextBlock() throws IOException {
					return AbstractMacroBlockContainer.this.buffer.attach(blockSequence.incrementAndGet(),
						MacroBlock.create(blockFactory, macroBlockSize, spare), false);
				}

				@Override
				public void flushEntry(Long key) throws IOException {
					AbstractMacroBlockContainer.this.buffer.flush(key);
				}
			};

			// Empty
			if ( ioLayer.getNumberOfBlocks() == 0L ) {
				this.head = headFactory.create(headBackend.nextBlock(), headBackend);
			}
			// Seek back to first macro-block.
			else {
				Block check = blockFactory.create(macroBlockSize);
				long mbId = ioLayer.getNumberOfBlocks() - 1;
				for (; mbId >= 0; mbId--) {
					ioLayer.readBlock(mbId, check);
					if ( MacroBlock.isMacroBlock(check) )
						break;
				}

				Managed<Long, MacroBlock> headBlock = mbId >= 0 ? this.buffer.get(mbId).orElseThrow() : headBackend.nextBlock();
				this.head = headFactory.create(headBlock, headBackend);
			}

		}
		catch (WrappingIOException wioex) {
			IOUtil.closeSilently(this.ioLayer);
			throw new IOException(String.format("Error opening MacroBlockContainer at %s", dir), wioex.getCause());
		}
		catch (IOException ioex) {
			IOUtil.closeSilently(this.ioLayer);
			throw new IOException(String.format("Error opening MacroBlockContainer at %s", dir), ioex);
		}
	}

	/**
	 * Creates the address translation layer to use.
	 * 
	 * @param io
	 *            The raw file access.
	 * @param blockFactory
	 *            the block factory.
	 * @param bufferFactory
	 *            the buffer factory.
	 * @param translationBufferSize
	 *            the size of the address translation buffer in number of
	 *            elements.
	 * @return The address translation layer to use.
	 * @throws IOException
	 *             On any error creating/loading the address translation layer.
	 */
	private AddressTranslationLayer createTranslationLayer(AddressTranslationType addressTranslationType, RawBlockIO io,
		BlockFactory blockFactory,
		ConcurrentBufferBackend<Long, TranslationBlock> backend,
		BufferFactory bufferFactory, int translationBufferSize) throws IOException {
		switch (addressTranslationType) {
			case MAIN_MEMORY:
				return InMemoryAddressTranslation.load(io, blockFactory);
			case PERSISTENT:
				Buffer<Long, TranslationBlock> buffer =
					bufferFactory.create(translationBufferSize, backend);
				return TreeAddressTranslation.load(io, blockFactory, buffer, blockSequence::incrementAndGet);
			default:
				throw new IllegalArgumentException("Unknown AddressTranslationLayer type: " + addressTranslationType);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return !closed;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() throws IOException {
		synchronized (closeLock) {
			if ( closed )
				return;
			closed = true;
			// Flush head & buffer
			head.close();
			buffer.close();

			// Close translation layer.
			translation.close(ioLayer);

			// Write all entries that were queued to ensure a sequential write pattern
			sequentializer.close();

			// Close the underlying I/O layer
			ioLayer.close();
		}
	}

	/**
	 * Ensures that the container is open.
	 * 
	 * @throws IllegalStateException
	 *             If this container is closed already.
	 */
	private void ensureOpen() {
		if ( closed )
			throw new IllegalStateException("Operation not permitted on closed MacroBlockContainer.");
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserve() throws IllegalStateException {
		ensureOpen();
		return translation.reserveEntryId();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException, IOException {
		ensureOpen();
		return translation.getTranslation(id).isPresent();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException, IOException {
		ensureOpen();
		return translation.isUpdateable(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException, IOException {
		ensureOpen();
		OptionalLong mbId = translation.getTranslation(id);

		if ( log.isDebugEnabled() ) {
			log.debug("Reading block {}.", id);
		}

		if ( mbId.isPresent() ) {
			try (ReadOnly<Long, MacroBlock> mb = buffer.getReadOnlyInstance(mbId.getAsLong())
				.orElseThrow(() -> createTranslationErrorMB(id, mbId.getAsLong()))) {
				MBGetResult result = mb.getValue().getEntry(id, copyOnGet)
					.orElseThrow(() -> createTranslationError(id, mbId.getAsLong()));
				result = finishGet(result);
				return Optional.of(blockFactory.fromBytes(result.getData().flip()));
			}
		}
		else {
			return Optional.empty();
		}
	}

	/**
	 * Fetches the remaining bytes for the given {@link MBGetResult} if
	 * required.
	 * 
	 * @param begin
	 *            The result to complete
	 * @return A result containing the complete entry.
	 * @throws IllegalStateException
	 *             If any of the references is corrupted
	 * @throws IOException
	 *             On any error fetching required MacroBlocks.
	 */
	private MBGetResult finishGet(final MBGetResult begin) throws IllegalStateException, IOException {
		MBGetResult result = begin;
		while (result.isPartial()) {
			final long mbId = result.getFollowUpId().orElseThrow();
			try (ReadOnly<Long, MacroBlock> mb = buffer.getReadOnlyInstance(mbId)
				.orElseThrow(() -> createTranslationErrorFollowUpMB(begin.getId(), mbId))) {
				result = mb.getValue().getProlog(begin.getId(), result.getData())
					.orElseThrow(() -> createTranslationErrorFollowUp(begin.getId(), mbId));
			}
		}
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(long id, Block value) throws IllegalStateException, IOException {
		ensureOpen();

		// The new value
		ByteBuffer bytes = value.getBytes();
		if ( bytes.remaining() != value.getSize() ) {
			throw new IllegalArgumentException(
				String.format("Update failed (id=%d). Size (%d) and remaining bytes (%d) of given block differ.", id,
					value.getSize(),
					bytes.remaining()));
		}

		OptionalLong mbId = translation.getTranslation(id);

		if ( log.isDebugEnabled() ) {
			log.debug("Updating block {}.", id);
		}

		// Update existing entry
		if ( mbId.isPresent() ) {
			try (Writable<Long, MacroBlock> fst = buffer.getWritableInstance(mbId.getAsLong())
					.orElseThrow(() -> createTranslationErrorMB(id, mbId.getAsLong()))) {

				MBEntryInfo ei = fst.get(mb -> mb.getEntryInfo(id))
						.orElseThrow(() -> createTranslationError(id, mbId.getAsLong()));

				// Full entries
				if (!ei.isPartialEntry()) {
					fst.modify(mb -> {
						// Good case -> in-place update
						if (MBModResult.SUCCESS == mb.updateEntry(id, bytes))
							return ModResult.modified();
							// Else insufficient space -> remove and re-add
						else {
							mb.removeEntry(id);
							return ModResult.modified();
						}
					});

					// Did not fit
					if (bytes.position() == 0) {
						fst.close(); // Close to avoid dead-locks
						translation.updateTranslation(id, head.add(id, value));
					}
				}
				// Partial entries
				else {
					processPartialEntryUpdate(id, value, ei, fst);
				}
			}
		}
		// Insert new entry
		else if ( isUpdateable(id) ) {
			translation.updateTranslation(id, head.add(id, value));
		}
		// Does not exist and id was not reserved
		else {
			throw new IllegalArgumentException(
				String.format("Update failed. ID %d not previously reserved.", id));
		}
	}

	/**
	 * Updates a partial entry. Either in-place or by a remove and re-add
	 * operation if the spare space is exceeded.
	 * 
	 * @param id
	 *            The id of the entry to update.
	 * @param value
	 *            The new value.
	 * @param firstInfo
	 *            MetaData of the entry.
	 * @param first
	 *            The MacroBlock where the current beginning of the entry is
	 *            stored.
	 * @throws IllegalStateException
	 *             If any inconsistencies are detected during the update
	 *             operation (e.g., the follow-up block is not present).
	 * @throws IOException
	 *             On any I/O error during this operation.
	 */
	private void processPartialEntryUpdate(long id, Block value, MBEntryInfo firstInfo,
		Writable<Long, MacroBlock> first) throws IllegalStateException, IOException {

		List<Writable<Long, MacroBlock>> affectedBlocks = new ArrayList<>();
		try {
			affectedBlocks.add(first);
			ByteBuffer bytes = value.getBytes();

			long additionalCapacity = 0L;
			// Collect all entries
			OptionalLong followUp = firstInfo.getFollowUpId();
			List<MBPrologInfo> infos = new ArrayList<>();

			while (followUp.isPresent()) {
				final long fuId = followUp.getAsLong();
				Writable<Long, MacroBlock> next = buffer.getWritableInstance(fuId)
					.orElseThrow(() -> createTranslationErrorFollowUpMB(id, fuId));
				affectedBlocks.add(next);
				additionalCapacity += next.get(MacroBlock::getRemainingCapacity);
				MBPrologInfo info = next.get(mb -> mb.getPrologInfo()
					.orElseThrow(() -> createTranslationErrorFollowUp(id, fuId)));
				if ( info.getId() != id ) {
					throw new IllegalStateException(String.format(
						"Inconsistency detected. Prolog of MacroBlock %d belongs to different entry. Expected: %d, Actual: %d",
							fuId, id, info.getId()));
				}
				infos.add(info);
				followUp = info.getFollowUpId();
			}

			// Fully fits into existing blocks
			if ( additionalCapacity + firstInfo.getSize() >= bytes.remaining() ) {
				Iterator<Writable<Long, MacroBlock>> mbIter = affectedBlocks.iterator();
				Iterator<MBPrologInfo> piIter = infos.iterator();

				mbIter.next().modify(mb -> {
					mb.updateEntry(id, bytes, firstInfo.getFollowUpId());
					return ModResult.modified();
				});

				while (mbIter.hasNext()) {
					mbIter.next().modify(mb -> {
						OptionalLong followUpId = piIter.next().getFollowUpId();
						if ( bytes.hasRemaining() ) {
							mb.updateProlog(id, bytes, followUpId);
						}
						else {
							mb.removeProlog();
						}
						return ModResult.modified();
					});
				}
			}
			// Else: Remove and add
			else {
				Iterator<Writable<Long, MacroBlock>> mbIter = affectedBlocks.iterator();

				// Remove partial entry
				mbIter.next().modify(mb -> {
					mb.removeEntry(id);
					return ModResult.modified();
				});

				// Remove overflow
				while (mbIter.hasNext()) {
					mbIter.next().modify(mb -> {
						mb.removeProlog();
						return ModResult.modified();
					});
				}

				// Release old macro-blocks
				for (var w : affectedBlocks)
					w.close();

				// Re-add
				translation.updateTranslation(id, head.add(id, value));
			}
		}
		finally {
			for (var w : affectedBlocks)
				w.close();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void remove(long id) throws IllegalStateException, IOException {
		ensureOpen();
		long mbId = translation.removeTranslation(id);

		if ( log.isDebugEnabled() ) {
			log.debug("Removing block {}.", id);
		}

		try (Writable<Long, MacroBlock> wmb = buffer.getWritableInstance(mbId)
			.orElseThrow(() -> createTranslationErrorMB(id, mbId))) {

			wmb.modify(mb -> {
				OptionalLong followUp = mb.removeEntry(id);
				try {
					finishRemove(id, followUp);
				}
				catch (IllegalStateException | IOException e) {
					log.warn(String.format(
						"Inconsistency detected while removing entry %d. Overflowing data could not be deleted. Continuing normal operation.",
						id), e);
				}
				return ModResult.modified();
			});
		}
		// If outer removal fails, re-add translation
		catch (IllegalStateException | IOException e) {
			log.warn(String.format("Remove failed for entry: %d.", id), e);
			translation.updateTranslation(id, mbId);
			throw e;
		}
	}

	/**
	 * Removes overflow data from the corresponding MacroBlocks, if a partial
	 * entry is removed.
	 * 
	 * @param id
	 *            The id of the removed entry.
	 * @param followUpId
	 *            The followUpId returned by the initial remove operation.
	 * @throws IllegalStateException
	 *             On any consistency error encountered during the remove
	 *             operation (e.g., the MacroBlock referenced by the give
	 *             followUpId does not contain overflow data).
	 * @throws IOException
	 *             On any error while retrieving the affected MacroBlocks.
	 */
	private void finishRemove(final long id, final OptionalLong followUpId) throws IllegalStateException, IOException {
		OptionalLong[] next = { followUpId };
		while (next[0].isPresent()) {
			final long nextId = next[0].getAsLong();
			try (Writable<Long, MacroBlock> wmb = buffer.getWritableInstance(nextId)
				.orElseThrow(() -> createTranslationErrorMB(id, nextId))) {
				wmb.modify(mb -> {
					// Check if entry ids match
					MBPrologInfo info = mb.getPrologInfo()
						.orElseThrow(() -> createTranslationErrorFollowUp(id, nextId));
					if ( info.getId() != id ) {
						throw new IllegalStateException(String.format(
							"Inconsistency detected. Prolog of MacroBlock %d belongs to different entry. Expected: %d, Actual: %d",
								nextId, id, info.getId()));
					}
					next[0] = mb.removeProlog();
					return ModResult.modified();
				});
			}
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete() throws IOException, IllegalStateException {
		synchronized (closeLock) {
			if ( !closed )
				throw new IllegalStateException("Delete failed. Only possible if closed.");
		}

		if ( log.isDebugEnabled() ) {
			log.info("Deleting MacroBlockContainer {} at {}.", name, dir);
		}

		Files.deleteIfExists(dataFile);

	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds() throws IOException {
		ensureOpen();
		return translation.getIds();
	}

	/**
	 * @return All files associated with this container.
	 */
	public List<Path> getAssociatedFiles() {
		return List.of(dataFile);
	}

	/**
	 * @return The path to the actual data file (i.e., the file where blocks are
	 *         stored).
	 */
	public Path getDataFilePath() {
		return dataFile;
	}

	private IllegalStateException createTranslationErrorMB(long blockId, long mbId) {
		return new IllegalStateException(String.format(
			"AddressTranslation corrupted. Expected entry %d in MacroBlock %d, but MacroBlock does not exist.",
			blockId, mbId));
	}

	private IllegalStateException createTranslationError(long blockId, long mbId) {
		return new IllegalStateException(String.format(
			"AddressTranslation corrupted. Expected entry %d in MacroBlock %d, but MacroBlock did not contain this entry.",
			blockId, mbId));
	}

	private IllegalStateException createTranslationErrorFollowUpMB(long blockId, long mbId) {
		return new IllegalStateException(String.format(
			"AddressTranslation corrupted. Expected follow-up for entry %d in MacroBlock %d, but MacroBlock does not exist.",
			blockId, mbId));
	}

	private IllegalStateException createTranslationErrorFollowUp(long blockId, long mbId) {
		return new IllegalStateException(String.format(
			"AddressTranslation corrupted. Expected follow-up for entry %d in MacroBlock %d, but MacroBlock does not contain a matching prolog.",
			blockId, mbId));
	}
}
