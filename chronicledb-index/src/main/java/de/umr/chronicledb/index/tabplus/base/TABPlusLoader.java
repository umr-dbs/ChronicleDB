package de.umr.chronicledb.index.tabplus.base;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import de.umr.chronicledb.io.container.Container;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;

/**
 * This class is responsible for loading a {@link AbstractTABPlusTree}. This may
 * either be a regular load or a recovery after a system crash. This class also
 * facilitates the periodic flushing of the tree's right flank.
 */
final class TABPlusLoader<Key extends Comparable<Key>, Value> implements Closeable {

	/** The logger */
	private static final Logger				log	= LogManager.getLogger();

	/** The index configuration */
	private final TABPlusConfig<Key, Value>	config;

	/** The index' container */
	private final Container container;

	/** The flank file */
	private final RawBlockIO				flankFile;

	private final IDPredictor<Key, Value>	idPredictor;

	/**
	 * Creates a new TABPlusLoader instance
	 * 
	 * @param config
	 *            The index configuration.
	 * @param container
	 *            The index' container.
	 * @throws IOException
	 *             On any I/O error during creation.
	 */
	public TABPlusLoader(TABPlusConfig<Key, Value> config, Container container) throws IOException {
		this.config = config;
		final Path flankFilePath = config.getDirectory().resolve(config.getName() + ".flk");
		this.flankFile = new FileChannelBlockIO(flankFilePath, config.getBlockSize(), false);
		this.container = container;
		this.idPredictor = new IDPredictor<>(config);
	}

	/**
	 * Writes out the current state of the index' right flank.
	 * 
	 * @param flank
	 *            The right flank to write.
	 * @throws IOException
	 *             On any I/O error.
	 */
	public synchronized void writeFlank(List<FlankEntry<Key, Value>> flank) throws IOException {
		flankFile.truncate(flank.size());
		for (int i = 0; i < flank.size(); i++)
			flankFile.writeBlock(i, flank.get(i).getPage().getBlock());
	}

	/**
	 * {@inheritDoc}
	 */
	public void close() throws IOException {
		this.flankFile.close();
	}

	/**
	 * Shortcut for creating a page from a block. Pages loaded by this method
	 * will not contain any spare space.
	 * 
	 * @param block
	 *            The block to create the page for.
	 * @return The page represented by the given block.
	 */
	private TABPlusPage<Key, Value> loadPage(Block block) {
		return TABPlusPage.load(config, block, 0f);
	}

	@SuppressWarnings("unchecked")
	private <T extends TABPlusPage<Key, Value>> T reloadPageWithSpare(T page) {
		return (T) TABPlusPage.load(config, page.getBlock(), config.getSpare());
	}

	/**
	 * Shortcut for creating a new empty page. Pages created by this method will
	 * not provide any spare space.
	 * 
	 * @param level
	 *            The level of the new page.
	 * @param prev
	 *            The previous neighbor reference of the new page.
	 * @return A new empty page for the given level.
	 */
	private TABPlusPage<Key, Value> newPage(int level, OptionalLong prev) {
		TABPlusPage<Key, Value> result = TABPlusPage.create(config, level, 0f);
		result.setPrev(prev);
		return result;
	}

	/**
	 * Loads the index state. Executing recovery actions if required.
	 * 
	 * @return The loaded/recovered transient index state.
	 * @throws IOException
	 *             On any error loading the state.
	 */
	public synchronized LoadResult<Key, Value> load() throws IOException {
		LoadResult<Key, Value> result;
		log.info("Loading TABPlusTree.");

		// Empty index case
		if ( flankFile.getNumberOfBlocks() == 0 ) {
			result = bruteForceRecovery();
		}
		else {
			// First try a regular load
			try {
				result = regularLoad();
			}
			catch (IllegalStateException | IOException e) {
				// Try recovery based on flank file
				log.info("Regular load failed: {}. Recovering.", e.getMessage());
				Block rootBlock = config.getBlockFactory().create(config.getBlockSize());
				flankFile.readBlock(flankFile.getNumberOfBlocks() - 1, rootBlock);
				IndexPage<Key, Value> flankRoot = loadPage(rootBlock).asIndex();

				try {
					result = recoverWithRoot(flankRoot);
				}
				catch (IllegalStateException | IOException e2) {
					// If everything fails, run brute force recovery
					log.warn("Fast recovery failed: {}. Performing brute-force recovery.", e.getMessage());
					result = bruteForceRecovery();
				}
			}
		}

		// Compute max key
		{
			TABPlusPage<Key, Value> leaf = result.flank.get(0).getPage();
			result.maxKey = leaf.getMaxKey(config.getValueDescription()).orElse(null);

			if ( result.maxKey == null && leaf.getPrev().isPresent() ) {
				leaf = loadPage(container.get(leaf.getPrev().getAsLong()).orElseThrow());
				result.maxKey = leaf.getMaxKey(config.getValueDescription()).orElse(null);
			}
		}

		// Compute min-key
		{
			TABPlusPage<Key, Value> work = result.flank.get(result.flank.size() - 1).getPage();
			while (work.isIndex()) {
				IndexEntry<Key, Value> ie = work.asIndex().getFirstChild(config.getValueDescription()).orElseThrow();
				work = loadPage(container.get(ie.getChildId()).orElseThrow());
			}
			result.minKey = work.asLeaf().getEntry(0)
					.map(config.getValueDescription().getKeyFunc()).orElse(null);
		}
		//		return result;
		return adjustIdsAndSpare(result);
	}

	/**
	 * After recovery there is an empty leaf and variable filled inner nodes in
	 * the right flank. Due to potential changes to the spare config, previously
	 * predicted next ids might be wrong. This method adjusts the ids in those
	 * cases. It also handles full nodes in cases the spare space was increased.
	 * 
	 * @param result The loaded right flank
	 * @return The right flank with adjusted spare space and predicted ids
	 * @throws IOException On any error adjusting links to predicted ids.
	 */
	private LoadResult<Key, Value> adjustIdsAndSpare(LoadResult<Key, Value> result)
			throws IOException {
		{
			FlankEntry<Key, Value> leaf = result.flank.get(0);
			result.flank.set(0, new FlankEntry<>(leaf.getPredictedId(), reloadPageWithSpare(leaf.getPage())));
		}

		for (int i = 1; i < result.flank.size(); i++) {
			FlankEntry<Key, Value> current = result.flank.get(i);
			IndexPage<Key, Value> page = current.getPage().asIndex();

			{
				IndexPage<Key, Value> withSpare = reloadPageWithSpare(page);
				if ( !withSpare.isFull(config.getValueDescription()) ) {
					page = withSpare;
				}
			}

			long predictedId = idPredictor.predictId(page, result.flank.get(i - 1).getPredictedId());
			fixMispredictedId(predictedId, page.getPrev());
			current.updatePredictedId(predictedId);
		}

		return result;
	}

	/**
	 * Fixes the next pointer of the previous sibling (identified by prevId) if
	 * necessary.
	 * 
	 * @param newPrediction
	 *            The new id
	 * @param prevId
	 *            The id of the previous sibling
	 * @throws IOException
	 *             On any error writing back the previous sibling.
	 */
	private void fixMispredictedId(long newPrediction, OptionalLong prevId) throws IOException {
		if ( !prevId.isPresent() )
			return;
		TABPlusPage<Key, Value> prev = loadPage(container.get(prevId.getAsLong()).orElseThrow());
		if ( newPrediction != prev.getNext().orElseThrow() ) {
			log.info("Repairing next reference on level {}: {} -> {}.", prev.getLevel(), prev.getNext().getAsLong(),
					newPrediction);
			prev.setNext(OptionalLong.of(newPrediction));
			container.update(prevId.getAsLong(), prev.getBlock());
		}
	}

	/**
	 * Performs a regular load. That is, the flank file is read and checked if
	 * there were no modifications to the index file after the creation of the
	 * flank.
	 * 
	 * @return The result, if loading succeeds.
	 * @throws IOException
	 *             On any I/O error
	 * @throws IllegalStateException
	 *             If a regular load is not possible due to an outdated flank
	 *             file.
	 */
	private LoadResult<Key, Value> regularLoad() throws IOException {
		LoadResult<Key, Value> result = new LoadResult<>();

		// The flank file is organized as follows: Block 0: Leaf, Block 1: Level 1 and so on.
		// Loop the flank file and recover the flank
		for (int i = 0; i < flankFile.getNumberOfBlocks(); i++) {
			final int level = i;
			Block block = config.getBlockFactory().create(config.getBlockSize());
			flankFile.readBlock(i, block);
			TABPlusPage<Key, Value> page = loadPage(block);

			// Root 
			if ( i == flankFile.getNumberOfBlocks() - 1 ) {
				// Leaf case
				long pRootId = 0L;

				if ( !page.isLeaf() ) {
					long nextChildId = result.flank.get(page.getLevel() - 1).getPredictedId();
					pRootId = idPredictor.predictId(page.asIndex(), nextChildId);
				}

				result.flank.add(new FlankEntry<>(pRootId, page));
			}
			// Non-Root
			else {
				// Read the previous sibling of the flank entry and
				// ensure that prev- and next pointers are in sync
				TABPlusPage<Key, Value> prev = container.get(page.getPrev().
				// Throw if no prev-id is set
						orElseThrow(() -> new IllegalStateException(String
								.format("Load failed. Level %d is not root level, but has no prev-id set.", level))))
						// Get page
						.map(this::loadPage)
						// Not prev page present
						.orElseThrow(
								() -> new IOException(String.format("Could not load prev-page for level %d.", level)));

				// Check, if the next-id of the previous sibling did not make it to the container.
				// In other words, check if the flank entry is outdated (because it was already written).
				if ( !container.contains(prev.getNext()
						// Fail if the previous sibling has no next pointer
						.orElseThrow(() -> new IllegalStateException(String.format(
								"Load failed. Persistent prev page on level %d does not have a next reference.",
								level)))) ) {

					long predictedId = prev.getNext().getAsLong();

					// Construct flank entry and add it to the result
					result.flank.add(new FlankEntry<>(predictedId, page));
				}
				// Fail, if the page pointed to by the previous reference is not present in the container
				else {
					throw new IllegalStateException(String.format(
							"Load failed. Flank file is outdated. Page from flank file for level %d was already written to container.",
							i));
				}
			}
		}
		return result;
	}

	/**
	 * Recovers the right flank by the help of the given (potentially outdated)
	 * root page. A requirement for this to work is that the given page is still
	 * the root of the tree and no pages exist on top of it.
	 * 
	 * @param root
	 *            The tree root.
	 * @return The recovered transient right flank if loading succeeds.
	 * @throws IOException
	 *             On any I/O error
	 * @throws IllegalStateException
	 *             If recovery fails because the given page is not a valid root
	 *             of the index.
	 */
	private LoadResult<Key, Value> recoverWithRoot(IndexPage<Key, Value> root) throws IOException {
		LoadResult<Key, Value> result = new LoadResult<>();
		RecoveryPage lastChild = getLastChild(root);
		result.flank.addAll(recoverRec(root, lastChild));

		long nextChildId = result.flank.get(root.getLevel() - 1).getPredictedId();
		long rootId = idPredictor.predictId(root, nextChildId);
		result.flank.add(new FlankEntry<>(rootId, root));

		assert !root.isFull(config.getValueDescription());
		
		log.info("Recovery finished. Root at level {} with predicted id {}.", root.getLevel(), rootId);

		return result;
	}

	/**
	 * Recursively recovers the tree level by level. Therefore, the given parent
	 * is filled up with entries from the current level. This method starts at
	 * the given begin and follows the next-references to the right end. During
	 * this pointer chasing, the entries are added to the given parent. After
	 * chasing is finished, the method proceeds recursively to the next lower
	 * level.
	 * 
	 * @param parent
	 *            The parent to be filled with missing child-nodes.
	 * @param begin
	 *            The node to begin pointer chasing at. This node is NOT added
	 *            to the parent.
	 * @return The recovered right flank (excluding the given parent node.
	 * @throws IOException
	 *             On any I/O error.
	 * @throws IllegalStateException
	 *             If recovery fails because given parent cannot hold all
	 *             discovered child entries (i.e., is outdated).
	 */
	private List<FlankEntry<Key, Value>> recoverRec(IndexPage<Key, Value> parent, final RecoveryPage begin)
			throws IOException {
		log.debug("Recovering level {}.", parent.getLevel());

		RecoveryPage lastSeen = begin;

		// Get first unknown child
		Optional<RecoveryPage> next = getNextNeighbor(lastSeen);
		// Chase next references.
		while (next.isPresent()) {
			RecoveryPage rp = next.get();

			// Extract separator
			Key separator = rp.page.getMaxKey(config.getValueDescription()).orElseThrow(() -> new IllegalStateException(
					String.format("Recovery failed. Found page without entries. page-id=%d.", rp.id)));

			// Compute aggregates
			AggregationValues<Value> aggs = rp.page.computeAggregates(config.getValueDescription()).orElseThrow();

			// Create index entry
			IndexEntry<Key, Value> ie = new IndexEntry<>(separator, rp.id, aggs);

			// If parent overflows something is wrong -> Brute force recovery.
			if ( !parent.append(ie, config.getValueDescription()).isPresent() ) {
				throw new IllegalStateException(String
						.format("Recovery failed. Overflow on level %d. Too many children found.", parent.getLevel()));
			}
			else {
				lastSeen = rp;
				next = getNextNeighbor(rp);
			}
		}

		// We do not permit full nodes
		if ( parent.isFull(config.getValueDescription()) ) {
			throw new IllegalStateException(String
					.format("Recovery failed. Overflow on level %d. Too many children found.", parent.getLevel()));
		}

		// Proceed recursively
		if ( lastSeen.page.isIndex() ) {
			IndexPage<Key, Value> nextParent = newPage(lastSeen.page.getLevel(), OptionalLong.of(lastSeen.id))
					.asIndex();
			RecoveryPage nextBegin = getLastChild(lastSeen.page.asIndex());
			List<FlankEntry<Key, Value>> result = recoverRec(nextParent, nextBegin);
			result.add(new FlankEntry<>(lastSeen.page.getNext().orElseThrow(), nextParent));
			return result;
		}
		// Terminate on leaf level
		else {
			List<FlankEntry<Key, Value>> result = new ArrayList<>();
			TABPlusPage<Key, Value> nextLeaf = newPage(TABPlusPage.LEAF_LEVEL, OptionalLong.of(lastSeen.id));
			result.add(new FlankEntry<>(lastSeen.page.getNext().orElseThrow(), nextLeaf));
			return result;
		}
	}

	/**
	 * If present, retrieves the next neighbor for the given page.
	 * 
	 * @param page
	 *            The page to retrieve the next neighbor for.
	 * @return The next neighbor for the given page.
	 * @throws IOException
	 *             On any I/O error
	 */
	private Optional<RecoveryPage> getNextNeighbor(RecoveryPage page) throws IOException {
		if ( page.page.getNext().isPresent() ) {
			return container.get(page.page.getNext().getAsLong()).map(this::loadPage)
					// Check linking is correct
					.map(np -> np.getPrev().orElseThrow() == page.id
							? new RecoveryPage(page.page.getNext().getAsLong(), np)
							: null);
		}
		else {
			return Optional.empty();
		}
	}

	/**
	 * Retrieves the last child (the child with the largest separator) from the
	 * given index page.
	 * 
	 * @param root
	 *            The index page to retrieve the last child for.
	 * @return The last child from the given index page.
	 */
	private RecoveryPage getLastChild(IndexPage<Key, Value> root) {
		return root.getMaxKey(config.getValueDescription())
				// Retrieve last known index entry
				.map(key -> root.findFirst(key, config.getValueDescription()).orElseThrow())
				// Retrieve block
				.map(ie -> {
					try {
						Block block = container.get(ie.getChildId()).orElseThrow(() -> new IllegalStateException(String
								.format("Recovery failed. Could not retrieve child node (id=%d).", ie.getChildId())));
						return new RecoveryPage(ie.getChildId(), loadPage(block));
					}
					catch (IOException ioex) {
						throw new IllegalStateException(String.format(
								"Recovery failed. Could not retrieve child node (id=%d).", ie.getChildId()), ioex);
					}
				})
				// Fail on empty page
				.orElseThrow(() -> new IllegalStateException(
						String.format("Recovery failed. Page at level %d has no entries.", root.getLevel())));
	}

	/**
	 * Executes a brute force recovery by scanning the whole index. This method
	 * searches for the leftmost max-level page, constructs a root node
	 * containing this node as single entry, and runs a regular recovery based
	 * on the constructed root.
	 * 
	 * @return The recovered transient right flank if loading succeeds.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private LoadResult<Key, Value> bruteForceRecovery() throws IOException {

		Optional<RecoveryPage> topPage = Optional.empty();
		
		log.debug("Scanning tree.");

		// Iterate all pages and remember first discovered max-level page.
		for (Iterator<Long> conIter = container.getIds(); conIter.hasNext();) {

			long pageId = conIter.next();
			TABPlusPage<Key, Value> check = loadPage(container.get(pageId).orElseThrow());

			if ( !topPage.isPresent() || topPage.get().page.getLevel() < check.getLevel() ) {
				topPage = Optional.of(new RecoveryPage(pageId, check));
			}
		}
		
		// Construct root
		if ( topPage.isPresent() ) {
			// Chase backwards to first page of the discovered max level.
			RecoveryPage rp = topPage.get();
			
			while (rp.page.getPrev().isPresent()) {
				long id = rp.page.getPrev().getAsLong();
				rp = new RecoveryPage(id, loadPage(container.get(id).orElseThrow()));
			}
			
			log.debug("Scan finished. Discovered top-level {}. Running regular recovery.", rp.page.getLevel());

			// Construct new root
			IndexPage<Key, Value> newRoot = newPage(rp.page.getLevel() + 1, OptionalLong.empty()).asIndex();
			Key separator = rp.page.getMaxKey(config.getValueDescription()).orElseThrow();
			AggregationValues<Value> aggs = rp.page.computeAggregates(config.getValueDescription()).orElseThrow();
			IndexEntry<Key, Value> ie = new IndexEntry<>(separator, rp.id, aggs);
			newRoot.append(ie, config.getValueDescription());
			// Run recovery with new root.
			return recoverWithRoot(newRoot);
		}
		// Empty container
		else {
			log.debug("Tree is empty.");
			LoadResult<Key, Value> result = new LoadResult<>();
			FlankEntry<Key, Value> firstLeaf = new FlankEntry<>(idPredictor.predictFirstLeafId(),
					newPage(TABPlusPage.LEAF_LEVEL, OptionalLong.empty()));
			result.flank.add(firstLeaf);
			return result;
		}
	}

	/* ************************************************************************
	 * 
	 * INNER CLASSES
	 * 
	 ************************************************************************** */

	/**
	 * Helper class that combines a page with its physical id.
	 */
	private class RecoveryPage {

		/** The physical id */
		private final long						id;
		/** The page */
		private final TABPlusPage<Key, Value>	page;

		/**
		 * Creates a new RecoveryPage instance
		 * 
		 * @param id
		 *            The physical id.
		 * @param page
		 *            The page.
		 */
		private RecoveryPage(long id, TABPlusPage<Key, Value> page) {
			this.id = id;
			this.page = page;
		}
	}

	/**
	 * The result of a {@link TABPlusLoader#load()} operation
	 * 
	 * @param <Key>
	 *            The index' key type.
	 * @param <Value>
	 *            The index' value type.
	 */
	public static class LoadResult<Key extends Comparable<Key>, Value> {

		/** The right flank of the index */
		private final List<FlankEntry<Key, Value>>	flank	= new ArrayList<>();
		/** The maximum key stored within the index */
		private Key					maxKey	= null;
		/** The minimum key stored within the index */
		private Key					minKey	= null;

		private LoadResult() {
		}

		/**
		 * @return The right flank of the index.
		 */
		public List<FlankEntry<Key, Value>> getFlank() {
			return this.flank;
		}

		/**
		 * @return The maximum key stored within the index.
		 */
		public Optional<Key> getMaxKey() {
			return Optional.ofNullable(this.maxKey);
		}

		/**
		 * @return The minimum key stored within the index.
		 */
		public Optional<Key> getMinKey() {
			return Optional.ofNullable(this.minKey);
		}
	}

}
