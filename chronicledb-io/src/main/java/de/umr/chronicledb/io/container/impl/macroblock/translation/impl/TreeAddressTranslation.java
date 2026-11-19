package de.umr.chronicledb.io.container.impl.macroblock.translation.impl;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.NavigableMap;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBEntryInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.AddressTranslationLayer;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;

/**
 * 
 */
public final class TreeAddressTranslation implements AddressTranslationLayer {

	private static final Logger log = LogManager.getLogger();

	public static TreeAddressTranslation load(RawBlockIO io, BlockFactory bf, Buffer<Long, TranslationBlock> buffer,
		Supplier<Long> blockIdSequence) throws IOException {
		TreeAddressTranslation result = new TreeAddressTranslation(io.getBlockSize(), bf, buffer, blockIdSequence);

		if ( io.getNumberOfBlocks() == 0 ) {
			log.info("Creating new TreeAddressTranslation.");
			result.rightFlank.add(TranslationBlock.create(bf, io.getBlockSize(), 0, 0L));
		}
		else {
			Block lastBlock = bf.create(io.getBlockSize());
			io.readBlock(io.getNumberOfBlocks() - 1, lastBlock);

			// Regular open
			if ( TranslationBlock.isTempRootBlock(lastBlock) ) {
				try {
					regularLoad(result, io, bf, lastBlock);
				}
				catch (IllegalStateException ise) {
					log.info("Loading of TreeAddressTranslation failed. Running recovery.", ise);
					recover(result, io, bf);
				}
			}
			// Recover
			else {
				recover(result, io, bf);
			}
		}
		return result;
	}

	private static void regularLoad(TreeAddressTranslation result, RawBlockIO io, BlockFactory bf, Block rootBlock)
		throws IOException {
		log.info("Loading TreeAddressTranslation.");
		// Truncate file
		io.truncate(io.getNumberOfBlocks() - 1);

		// Restore
		TranslationBlock root = TranslationBlock.load(io.getBlockSize(), rootBlock);
		root.setRegularBlock();
		result.idSequence.set(root.getParentPrevId().orElseThrow());
		result.rightFlank.add(0, root);

		for (int i = root.getLevel() - 1; i >= 0; i--) {
			Block flankBlock = bf.create(io.getBlockSize());
			io.readBlock(io.getNumberOfBlocks() - 1, flankBlock);

			TranslationBlock next = TranslationBlock.load(io.getBlockSize(), flankBlock);
			if ( !next.isTempBlock() || next.getLevel() != i ) {
				throw new IllegalStateException(String.format(
					"Error while opening address translation. Expected temp level-%d block, found level-%d block.", i,
					next.getLevel()));
			}
			else {
				next.setRegularBlock();
				result.rightFlank.add(0, next);
				io.truncate(io.getNumberOfBlocks() - 1);
			}
		}

		log.info("Finished loading TreeAddressTranslation. Levels: {}, Last valid id: {}.", result.rightFlank.size(),
			result.idSequence.get());
	}
	
	private static boolean isValid( MBEntryInfo ei, RawBlockIO io, BlockFactory bf ) {
		if ( !ei.isPartialEntry() )
			return true;
		
		Block fuBlock = bf.create(io.getBlockSize());
		OptionalLong followUp = ei.getFollowUpId();
		while ( followUp.isPresent() ) {
			try {
				io.readBlock(followUp.orElseThrow(), fuBlock);
				followUp = MacroBlock.load(io.getBlockSize(), fuBlock).getPrologInfo().orElseThrow().getFollowUpId();
				
			} catch ( Exception e ) {
				log.info("Discovered invalid partial mapping for entry {}. Discarding.", ei.getId() );
				return false;
			}
		}
		return true;
	}

	private static void recover(TreeAddressTranslation result, RawBlockIO io, BlockFactory bf) throws IOException {
		log.info("Recovering TreeAddressTranslation.");
		result.rightFlank.clear();
		long time = -System.currentTimeMillis();
		// Remove temporary mapping information
		while (io.getNumberOfBlocks() > 0) {
			final Block data = bf.create(io.getBlockSize());
			io.readBlock(io.getNumberOfBlocks() - 1, data);

			if ( TranslationBlock.isTempRootBlock(data) || TranslationBlock.isTempBlock(data) )
				io.truncate(io.getNumberOfBlocks() - 1);
			else
				break;
		}

		// Remember this and set own block-sequence, given sequence is not initialized at this stage
		final Supplier<Long> origBlockSequence = result.blockIdSequence;
		result.blockIdSequence = new Supplier<>() {

			final AtomicLong recoveryBlockSequence = new AtomicLong(io.getNumberOfBlocks() - 1);

			@Override
			public Long get() {
				return recoveryBlockSequence.incrementAndGet();
			}
		};

		NavigableMap<Integer, RecoveryTB> discoveredLevels = new TreeMap<>();
		SortedMap<Long, Long> discoveredMappings = new TreeMap<>();

		// Loop backward and collect infos
		for (long i = io.getNumberOfBlocks() - 1; i >= 0 &&
			(!discoveredLevels.containsKey(0) || discoveredMappings.isEmpty() ||
				discoveredMappings.firstKey() >= discoveredLevels.get(0).tb.getIdRangeEnd()); i--) {
			final Block data = bf.create(io.getBlockSize());
			io.readBlock(i, data);
			if ( MacroBlock.isMacroBlock(data) ) {
				for (MBEntryInfo ei : MacroBlock.load(io.getBlockSize(), data).getInfo().getEntries()) {
					if ( isValid(ei, io, bf) )
						discoveredMappings.put(ei.getId(), i);
					else {
						MacroBlock.load(io.getBlockSize(), data).removeEntry(ei.getId());
						io.writeBlock(i, data);
					}
				}
			}
			else if ( TranslationBlock.isTranslationBlock(data) ) {
				TranslationBlock tb = TranslationBlock.load(io.getBlockSize(), data);
				if ( !discoveredLevels.containsKey(tb.getLevel() - 1) )
					discoveredLevels.putIfAbsent(tb.getLevel(), new RecoveryTB(i, tb));
			}
		}

		// Rebuild right flank
		if ( discoveredLevels.containsKey(0) ) {
			// Process discovered levels, i.e., fully written blocks.
			// We exploit that a node x at level i containing node y at level i-1 is written
			// after node y.
			int level = 0;
			for (; discoveredLevels.containsKey(level); level++) {
				final RecoveryTB anchor = discoveredLevels.get(level);
				// Create next 
				TranslationBlock next =
					TranslationBlock.create(bf, io.getBlockSize(), level, anchor.tb.getIdRangeEnd());
				next.setPrevId(anchor.macroBlockId);
				result.rightFlank.add(next);
			}

			// Rebuild level by level
			for (; result.rightFlank.get(level - 1).getPrevId().isPresent(); level++) {
				final Block data = bf.create(io.getBlockSize());
				final long firstChildId = result.rightFlank.get(level - 1).getPrevId().getAsLong();
				io.readBlock(firstChildId, data);
				final TranslationBlock firstChild = TranslationBlock.load(io.getBlockSize(), data);

				Deque<ParentMapping> levelBlocks = new ArrayDeque<>();
				levelBlocks.addFirst(new ParentMapping(firstChildId, firstChild.getIdRangeBegin()));

				// Collect all nodes with same parent

				final Block nodeData = bf.create(io.getBlockSize());
				final OptionalLong parentPrevId = firstChild.getParentPrevId();
				OptionalLong prevId = firstChild.getPrevId();
				while (prevId.isPresent()) {
					io.readBlock(prevId.getAsLong(), nodeData);
					TranslationBlock prevBlock = TranslationBlock.load(io.getBlockSize(), nodeData);
					// First with different parent -> Done
					if ( !prevBlock.getParentPrevId().equals(parentPrevId) ) {
						break;
					}
					// Attach
					else {
						levelBlocks.addFirst(new ParentMapping(prevId.getAsLong(), prevBlock.getIdRangeBegin()));
						prevId = prevBlock.getPrevId();
					}
				}

				// Create new level node based on discovered children
				TranslationBlock parent =
					TranslationBlock.create(bf, io.getBlockSize(), level, levelBlocks.getFirst().idRangeStart);
				if ( parentPrevId.isPresent() )
					parent.setPrevId(parentPrevId.getAsLong());
				for (ParentMapping pm : levelBlocks) {
					parent.updateTranslation(pm.idRangeStart, pm.macroBlockId);
				}
				result.rightFlank.add(parent);
			}

			result.idSequence.set(result.rightFlank.get(0).getIdRangeBegin() - 1);

		}
		else {
			result.rightFlank.add(TranslationBlock.create(bf, io.getBlockSize(), 0, 0L));
		}

		// Attach remaining entries
		if ( !discoveredMappings.isEmpty() ) {
			result.idSequence.set(discoveredMappings.lastKey());
			for (Entry<Long, Long> e : discoveredMappings.entrySet()) {
				result.reserved.add(e.getKey());
				result.updateTranslation(e.getKey(), e.getValue());
			}
		}

		// Reset block id sequence
		result.blockIdSequence = origBlockSequence;

		time += System.currentTimeMillis();
		log.info("TreeAddressTranslation Recovery finished in {} ms.", time);
	}

	private static class RecoveryTB {

		final long				macroBlockId;
		final TranslationBlock	tb;

		public RecoveryTB(long macroBlockId, TranslationBlock tb) {
			this.macroBlockId = macroBlockId;
			this.tb = tb;
		}
	}

	private static class ParentMapping {

		final long	macroBlockId;
		final long	idRangeStart;

		public ParentMapping(long macroBlockId, long idRangeStart) {
			this.macroBlockId = macroBlockId;
			this.idRangeStart = idRangeStart;
		}
	}

	private final int								blockSize;

	private final int								mappingsPerBlock;

	private final BlockFactory						factory;

	private final AtomicLong						idSequence;

	private final Set<Long>							reserved;

	private final Buffer<Long, TranslationBlock>	buffer;

	private final List<TranslationBlock>			rightFlank;

	// Maps ranges of entry ids to the corresponding leaf block id
	// This requires 16 bytes per leaf, and thus there is no need to restrict
	// this mapping in size.
	private final Map<Long, Long>					leafMapping;

	private Supplier<Long>							blockIdSequence;

	/**
	 * Creates a new TreeAddressTranslation instance
	 */
	private TreeAddressTranslation(int blockSize, BlockFactory factory, Buffer<Long, TranslationBlock> buffer,
		Supplier<Long> blockIdSequence) {
		this.blockSize = blockSize;
		this.mappingsPerBlock = TranslationBlock.getMappingsPerBlock(blockSize);
		this.factory = factory;
		this.idSequence = new AtomicLong(-1L);
		this.reserved = ConcurrentHashMap.newKeySet(Runtime.getRuntime().availableProcessors() * 2);
		this.buffer = buffer;
		this.blockIdSequence = blockIdSequence;

		this.rightFlank = new ArrayList<>();
		this.leafMapping = new HashMap<>();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserveEntryId() {
		long result = idSequence.incrementAndGet();
		reserved.add(result);
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long entryId) throws IllegalStateException, IOException {
		return getTranslation(entryId).isPresent();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long entryId) throws IllegalStateException, IOException {
		if ( entryId < 0 )
			throw new IllegalArgumentException(String.format("IsUpdateable failed. Invalid entry id: %d.", entryId));
		return entryId <= idSequence.get() && (reserved.contains(entryId) || contains(entryId));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public OptionalLong getTranslation(long entryId) throws IllegalStateException, IOException {
		if ( entryId < 0 )
			throw new IllegalArgumentException(String.format("GetTranslation failed. Invalid entry id: %d.", entryId));
		else if ( entryId > idSequence.get() || reserved.contains(entryId) )
			return OptionalLong.empty();

		// Shortcut
		TranslationBlock begin;
		synchronized (rightFlank) {
			begin = rightFlank.get(0);
		}
		if ( begin.isInMappedRange(entryId) ) {
			return begin.getTranslation(entryId);
		}
		// Not yet stored
		else if ( begin.getIdRangeEnd() <= entryId ) {
			return OptionalLong.empty();
		}
		// Somewhere back
		else {
			try (Managed<Long, TranslationBlock> l = retrieveLeaf(entryId)) {
				return l.get(tb -> tb.getTranslation(entryId));
			}
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public OptionalLong updateTranslation(long entryId, long macroBlockId) throws IllegalArgumentException, IOException {
		if ( !isUpdateable(entryId) )
			throw new IllegalArgumentException(
					String.format("UpdateTranslation failed. Invalid entry id: %d.", entryId));
		else if ( macroBlockId < 0 )
			throw new IllegalArgumentException(
					String.format("UpdateTranslation failed. Invalid MacroBlock id: %d.", macroBlockId));


		// Shortcut
		synchronized (rightFlank) {
			TranslationBlock begin = rightFlank.get(0);
			if ( begin.isInMappedRange(entryId) ) {
				reserved.remove(entryId);
				return begin.updateTranslation(entryId, macroBlockId);
			}
			// Grow
			else if ( begin.getIdRangeEnd() <= entryId ) {
				reserved.remove(entryId);
				return growAndUpdate(entryId, macroBlockId);
			}
		}

		// Somewhere back
		try (Managed<Long, TranslationBlock> l = retrieveLeaf(entryId)) {
			OptionalLong[] result = { OptionalLong.empty() };
			l.modify(tb -> {
				result[0] = tb.updateTranslation(entryId, macroBlockId);
				return ModResult.modified();
			});
			// Flush immediately
			buffer.flush(l.getKey());
			reserved.remove(entryId);
			return result[0];
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long removeTranslation(long entryId) throws IllegalArgumentException, IOException {
		if ( entryId < 0 ||  entryId > idSequence.get() || reserved.contains(entryId) )
			throw new IllegalArgumentException(String.format("GetTranslation failed. Invalid entry id: %d.", entryId));

		final Supplier<IllegalArgumentException> notFound = () ->  new IllegalArgumentException(String.format("GetTranslation failed. Invalid entry id: %d.", entryId));

		// Shortcut
		synchronized (rightFlank) {
			TranslationBlock begin = rightFlank.get(0);
			if ( begin.isInMappedRange(entryId) ) {
				return begin.removeTranslation(entryId).orElseThrow(notFound);
			}
		}

		// Somewhere back
		try (Managed<Long, TranslationBlock> l = retrieveLeaf(entryId)) {
			OptionalLong[] result = { OptionalLong.empty() };
			l.modify(tb -> {
				result[0] = tb.removeTranslation(entryId);
				return ModResult.modified();
			});
			// Flush immediately
			buffer.flush(l.getKey());
			return result[0].orElseThrow(notFound);
		}
	}

	private OptionalLong growAndUpdate(long entryId, long macroBlockId)
		throws IllegalStateException, IOException {
		TranslationBlock begin = rightFlank.get(0);

		while (!begin.isInMappedRange(entryId)) {
			// Persist and anchor in parent level
			try (Managed<Long, TranslationBlock> attached = attachEntry(begin)) {
				anchorInParentLevel(attached);
				buffer.flush(attached.getKey());
				// Create new block
				begin = TranslationBlock.create(factory, blockSize, 0, begin.getIdRangeEnd());
				begin.setPrevId(attached.getKey());
			}
			catch (WrappingIOException wio) {
				throw wio.getCause();
			}
		}
		rightFlank.set(0, begin);
		return begin.updateTranslation(entryId, macroBlockId);
	}

	private void anchorInParentLevel(Managed<Long, TranslationBlock> attached) throws IOException {
		attached.modify(tb -> {
			int level = tb.getLevel();

			// Grow
			if ( level + 1 == rightFlank.size() ) {
				TranslationBlock root = createBlock(level + 1, tb.getIdRangeBegin());
				root.updateTranslation(tb.getIdRangeBegin(), attached.getKey());
				rightFlank.add(root);
			}
			// Attach
			else {
				TranslationBlock parent = rightFlank.get(level + 1);
				parent.updateTranslation(tb.getIdRangeBegin(), attached.getKey());
				OptionalLong pPrev = parent.getPrevId();
				if ( pPrev.isPresent() )
					tb.setParentPrevId(pPrev.getAsLong());

				// Roll-over
				if ( parent.getIdRangeEnd() == tb.getIdRangeEnd() ) {
					try (Managed<Long, TranslationBlock> attachedParent = attachEntry(rightFlank.get(level + 1))) {
						anchorInParentLevel(attachedParent);
						buffer.flush(attachedParent.getKey());
						// Create new flank entry and link
						TranslationBlock newParent = createBlock(level + 1, tb.getIdRangeEnd());
						newParent.setPrevId(attachedParent.getKey());
						rightFlank.set(level + 1, newParent);
					}
					catch (IOException e) {
						throw new WrappingIOException(e);
					}
				}

			}
			return ModResult.modified();
		});
	}

	private Managed<Long, TranslationBlock> attachEntry(TranslationBlock tb) throws IllegalStateException, IOException {
		long id = blockIdSequence.get();
		// Is a leaf -> Attach the corresponding mapping
		if ( tb.getLevel() == 0 ) {
			leafMapping.put(tb.getIdRangeBegin() / mappingsPerBlock, id);
		}
		return buffer.attach(id, tb, false);
	}

	private TranslationBlock createBlock(int level, long startId) {
		return TranslationBlock.create(factory, blockSize, level, startId);
	}

	/**
	 * Fetches the leaf that holds the mapping for the given entry id.
	 * 
	 * @param entryId
	 *            The entry id to fetch the leaf for.
	 * @return The leaf that holds the mapping for the given entry id.
	 * @throws IllegalStateException
	 *             On any inconsistency encountered in the mapping tree.
	 * @throws IOException
	 *             On any error communicating with the {@link Buffer}.
	 */
	private Managed<Long, TranslationBlock> retrieveLeaf(long entryId)
		throws IllegalStateException, IOException {

		try {
			final long leafMacroBlockId = getLeafMacroBlockId(entryId);
			return buffer.get(leafMacroBlockId).orElseThrow(() -> createTranslationErrorMB(entryId, leafMacroBlockId));
		}
		catch (WrappingIOException wio) {
			throw wio.getCause();
		}
	}

	private long getLeafMacroBlockId(long entryId) {
		final long leafId = entryId / mappingsPerBlock;
		return leafMapping.computeIfAbsent(leafId, key -> {
			try {
				return computeLeafMapping(entryId);
			}
			catch (IOException e) {
				throw new WrappingIOException(e);
			}
		});
	}

	/**
	 * Helper used to compute macro-block id of the leaf that contains the
	 * mapping for the given entry id.
	 * 
	 * @param entryId
	 *            The entry id to compute the leaf block id for.
	 * @return The MacroBlock id of the leaf that contains the mapping for the
	 *         given entry id.
	 * @throws IllegalStateException
	 *             On any inconsistency encountered in the mapping tree.
	 * @throws IOException
	 *             On any error communicating with the {@link Buffer}.
	 */
	private long computeLeafMapping(long entryId) throws IllegalStateException, IOException {

		TranslationBlock current;
		synchronized (rightFlank) {
			current = rightFlank.get(0);

			// Walk up the tree
			for (int i = 1; !current.isInMappedRange(entryId) && i < rightFlank.size(); i++) {
				current = rightFlank.get(i);
			}
		}

		// Walk down the tree
		long childId = current.getTranslationOrThrow(entryId);

		// Short-circuit for level 1
		if ( current.getLevel() == 1 )
			return childId;

		final long rootMbId = childId;
		Managed<Long, TranslationBlock> buffered =
			buffer.get(childId).orElseThrow(() -> createTranslationErrorMB(entryId, rootMbId));
		try {
			while (buffered.get(TranslationBlock::getLevel) > 1) {
				childId = buffered.get(tb -> tb.getTranslationOrThrow(entryId));
				buffered.close();
				final long mbId = childId;
				buffered = buffer.get(childId).orElseThrow(() -> createTranslationErrorMB(entryId, mbId));
			}
			return buffered.get(tb -> tb.getTranslationOrThrow(entryId));
		}
		finally {
			buffered.close();
		}
	}

	/**
	 * Creates an error if an inconsistency is detected in the mapping tree.
	 * 
	 * @param entryId
	 *            The entry that was tried to look up.
	 * @param mbId
	 *            The macro-block that a mapping referred to, but could not be
	 *            retrieved.
	 * @return An exception reflecting the error.
	 */
	private IllegalStateException createTranslationErrorMB(long entryId, long mbId) {
		return new IllegalStateException(String.format(
			"AddressTranslation corrupted. Mapping for entry %d pointed to non-existing MacroBlock %d.",
			entryId, mbId));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close(RawBlockIO io) throws IOException {
		this.buffer.close();
		// Persist state
		// Inner + leaves
		for (int i = 0; i < this.rightFlank.size() - 1; i++) {
			rightFlank.get(i).setTempBlock();
			io.writeBlock(io.getNumberOfBlocks(), rightFlank.get(i));
		}

		// Remove reserved bit
		List<Long> reservedList = new ArrayList<>(reserved);
		reservedList.sort(Comparator.reverseOrder());

		for (Long id : reservedList) {
			if (id != idSequence.compareAndExchange(id, id - 1) )
				break;
		}

		// Root
		TranslationBlock root = rightFlank.get(rightFlank.size() - 1);
		root.setTempRootBlock();
		// We encode the id-sequence here
		root.setParentPrevId(idSequence.get());
		io.writeBlock(io.getNumberOfBlocks(), root);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds() {

		return new Iterator<>() {

			private long	nextId	= -1L;
			private Long	next	= computeNext();

			/**
			 * {@inheritDoc}
			 */
			@Override
			public boolean hasNext() {
				return next != null;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public Long next() {
				Long result = next;
				next = computeNext();
				return result;
			}

			private Long computeNext() {
				for (nextId++; nextId <= idSequence.get(); nextId++) {
					try {
						if ( getTranslation(nextId).isPresent() )
							return nextId;
					}
					catch (IOException ex) {
						throw new WrappingIOException(String.format("Error checking id %d.", nextId), ex);
					}
				}
				return null;
			}
		};
	}
}
