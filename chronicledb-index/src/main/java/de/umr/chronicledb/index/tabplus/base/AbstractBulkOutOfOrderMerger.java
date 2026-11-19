package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.cursor.impl.PeekableCursor;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.MergeUtil;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Basic implementation for merging out-of-order data into the primary
 * index.Typically, an implementation of this class is weaved with an
 * implementation of {@link AbstractQueryScope} to ensure query semantics.
 * <p>
 * Implementors must provide implementations for reserving ids on persistent
 * storage and retrieving pages for modification.
 */
public abstract class AbstractBulkOutOfOrderMerger<Key extends Comparable<Key>, Value> extends BaseTreeScope<Key, Value>
	implements OutOfOrderMerger<Key,Value> {

	private static final Logger log = LogManager.getLogger();

	/** The tree configuration */
	private final TABPlusConfig<Key, Value>	config;

	/** The callback to commit the changes to */
	private final IndexModificationCallback<Value> callback;

	private final AtomicLong tmpFlankSequence = new AtomicLong(Long.MAX_VALUE);

	private OptionalLong lastReserved = OptionalLong.empty();

	private long originallyPredictedLeafId;

	protected AbstractBulkOutOfOrderMerger(TABPlusConfig<Key, Value> config,
										   TABPlusStateSnapshot<Key, Value> snapshot,
										   IndexModificationCallback<Value> callback) {
		super(config, snapshot);
		this.config = config;
		this.callback = callback;
	}

	/**
	 * @return A fresh id for saving new data on persistent storage.
	 * @throws IOException
	 *             On any I/O error.
	 */
	protected abstract long doReserveId() throws IOException;

	/**
	 * Saves the given page on persistent storage using the given id.
	 * 
	 * @param id
	 *            The id of the page.
	 * @param page
	 *            The page to save.
	 * @throws IOException
	 *             On any I/O error.
	 */
	protected abstract void persist(long id, TABPlusPage<Key, Value> page) throws IOException;

	protected abstract void flush(long id) throws IOException;

	/**
	 * Retrieves a writable instance of the page with the given id.
	 * 
	 * @param id
	 *            The id of the page.
	 * @return A writable instance of the page with the given id.
	 * @throws IOException On any I/O error retrieving the page.
	 */
	protected abstract Optional<Writable<Long, TABPlusPage<Key, Value>>> retrieveForModify(long id) throws IOException;

	private long reserveId() throws IOException {
		long result = doReserveId();
		this.lastReserved = OptionalLong.of(result);
		return result;
	}

	/**
	 * Merges the given values into the tree.
	 * 
	 * @param entries
	 *            The entries to merge.
	 * @return The new right flank of the tree.
	 * @throws IOException
	 *             On any I/O error.
	 */
	@Override
	public final Result<Key, Value> merge(Iterator<Value> entries) throws IOException {
		log.debug("Merging out-of-order items.");

		var fr = new FlightRecorder<Value>();

		// We temporary change the id's of the flank
		tmpFlankSequence.set(Long.MAX_VALUE);
		long oldFlankId = getRootId();
		long nextId = tmpFlankSequence.decrementAndGet();
		TABPlusPage<Key,Value> flankPage = transientFlank.remove(getRootId());
		setRootId(nextId);
		transientFlank.put(nextId,flankPage);

		while ( flankPage.isIndex() ) {
			KeyValue<Integer, IndexEntry<Key,Value>> ie = flankPage.asIndex().getLastChildWithIndex(config.getValueDescription()).orElseThrow();
			nextId = tmpFlankSequence.decrementAndGet();
			oldFlankId = ie.getValue().getChildId();
			IndexEntry<Key,Value> replace = new IndexEntry<>(ie.getValue().getKey(), nextId, ie.getValue().getAggregates());
			flankPage.asIndex().updateEntry(ie.getKey(),replace, config.getValueDescription());
			flankPage = transientFlank.remove(ie.getValue().getChildId());
			transientFlank.put(nextId,flankPage);

			// Adjust next pointers
			repairNextReference(flankPage.getPrev(), nextId);
		}

		// Remap Leaf
		for (int i = 0; i < flankPage.asLeaf().getEntryCount(); i++) {
			fr.moved(flankPage.asLeaf().getEntry(i).orElseThrow(), new TID(oldFlankId, i), new TID(nextId, i));
		}

		// Reset
		this.originallyPredictedLeafId = oldFlankId;
		this.lastReserved =  OptionalLong.empty();

		MapperCursor<Value, KeyValue<Key,Value>> mc = new MapperCursor<>(Cursor.wrap(entries), (v) -> new KeyValue<>(config.getValueDescription().getKeyFunc().apply(v),v));
		PeekableCursor<KeyValue<Key,Value>> pc = new PeekableCursor<>(mc).open();

		Key minKey = null;
		if (pc.hasNext())
			minKey = pc.peek().getKey();

		while (pc.hasNext() && !getSnapshot().getKeyRange().isLeftOf(pc.peek().getKey()) )
			merge(pc,fr);

		Key maxKey = transientFlank.values().stream().filter(TABPlusPage::isLeaf).findFirst().map(lp -> lp.getMaxKey(config.getValueDescription()).orElseThrow()).orElseThrow();
		return new Result<>(minKey,maxKey,release(fr),pc);
	}

	/**
	 * Merges a single value into the tree.
	 * 
	 * @param pc
	 *            The values to merge.
	 * @param fr
	 * 	   		  The flight-recorder for tracking changes in TIDs
	 * @throws IOException
	 *             On any I/O error.
	 */
	private void merge(PeekableCursor<KeyValue<Key,Value>> pc, FlightRecorder<Value> fr) throws IOException {

		try ( Writable<Long, TABPlusPage<Key, Value>> root = getWritable(getRootId()).orElseThrow() ) {
			if (log.isTraceEnabled())
				log.trace("Merging item {}.", pc.peek());

			// Insert value
			List<IndexEntry<Key, Value>> result =
					insertRek(root, pc, fr);

			// Tree grows
			if (result.size() > 1) {
				createNewTreeTop(result);
			}
		}
	}

	/**
	 * Recursively adds new top index layers to the tree until a single root node can fit all index entries.
	 * @param indexEntries The index entries to insert into the current top layer.
	 * @throws IOException On any I/O error.
	 */
	private void createNewTreeTop(List<IndexEntry<Key, Value>> indexEntries) throws IOException {
		TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();
		int index = 0;
		List<IndexPage<Key, Value>> newPages = new ArrayList<>();
		IndexPage<Key, Value> newRoot = null;
		while (index < indexEntries.size()) {
			newRoot = newPage(transientFlank.size(), OptionalLong.empty()).asIndex();
			newPages.add(newRoot);
			while (newRoot.append(indexEntries.get(index), desc).isPresent() && ++index < indexEntries.size());
		}
		if (newPages.size() == 1) {
			log.debug("Tree grew due to out-of-order merge. New root at level {}.", newRoot.getLevel());
			long newRootId = tmpFlankSequence.decrementAndGet();
			transientFlank.put(newRootId, newRoot);
			setRootId(newRootId);
		} else {
			List<IndexEntry<Key, Value>> newIndexEntries = new ArrayList<>();
			List<Long> newIds = new ArrayList<>();
			for (int i = 0; i < newPages.size() - 1; ++i) {
				newIds.add(reserveId());
			}
			newIds.add(tmpFlankSequence.decrementAndGet());
			for (int i = 0; i < newPages.size() - 1; ++i) {
				long prevID = newIds.get(i);
				long nextID = newIds.get(i + 1);
				var prevPage = newPages.get(i);
				var nextPage = newPages.get(i + 1);
				prevPage.setNext(OptionalLong.of(nextID));
				nextPage.setPrev(OptionalLong.of(prevID));
				persist(prevID, prevPage);
				newIndexEntries.add(new IndexEntry<>(
						prevPage.getMaxKey(desc).orElseThrow(),
						prevID,
						prevPage.computeAggregates(desc).orElseThrow()
				));
			}
			final var flankPage = newPages.get(newPages.size() - 1);
			final long flankID = newIds.get(newIds.size() - 1);
			newIndexEntries.add(new IndexEntry<>(
					flankPage.getMaxKey(desc).orElseThrow(),
					flankID,
					flankPage.computeAggregates(desc).orElseThrow()
			));
			transientFlank.put(flankID, flankPage);
			createNewTreeTop(newIndexEntries);
		}
	}

	/**
	 * Recursively inserts the given values into the given page. The
	 * result is either a single index-entry or two index entries. A single
	 * entry is returned, if the given page was not split due to an overflow.
	 * Two entries are returned in case of a split. In both cases the parent
	 * page must be updated since aggregates have changed.
	 * 
	 * @param page
	 *            The page to insert the pair into.
	 * @param pc
	 *            The values to insert.
	 * @return The resulting index entries.
	 */
	private List<IndexEntry<Key, Value>> insertRek(Writable<Long, TABPlusPage<Key, Value>> page, PeekableCursor<KeyValue<Key,Value>> pc, FlightRecorder<Value> fr) throws IOException {

		List<IndexEntry<Key, Value>> result = new ArrayList<>();

		page.modify(p -> {
			try {
				if ( p.isLeaf() ) {
					LeafPage<Key, Value> leaf = p.asLeaf();
					result.addAll(handleLeafInsert(page.getKey(), leaf, pc, fr));
				}
				else {
					IndexPage<Key, Value> index = p.asIndex();
					result.addAll(handleIndexInsert(page.getKey(), index, pc, fr));
				}
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}

			return ModResult.modified();
		});
		if ( !(page instanceof TransientWritable) )
			flush(page.getKey());
		return result;
	}

	/**
	 * Handles insertions for inner nodes aka. index pages.
	 * 
	 * @param pageId
	 *            The id of the index page to insert into.
	 * @param index
	 *            The index page to insert into.
	 * @param pc
	 *            The values to insert.
	 * @param fr
	 * 	   		  The flight-recorder for tracking changes in TIDs
	 * @return The resulting index entries (see
	 *         {@link #insertRek(Writable, PeekableCursor, FlightRecorder)} for a detailed
	 *         description).
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> handleIndexInsert(long pageId, IndexPage<Key, Value> index, PeekableCursor<KeyValue<Key,Value>> pc, FlightRecorder<Value> fr) throws IOException {
		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();

		final Key maxKey = index.getMaxKey(desc).orElseThrow();
		final Iterator<KeyValue<Integer, IndexEntry<Key, Value>>> entries = index.findAllWithIndex(pc.peek().getKey(),desc);

		if ( !entries.hasNext() ) {
			throw new IllegalStateException(String.format(
					"Entry %s -> %s was scheduled for out-of-order insert, but is not in key-range of current tree.",pc.peek().getKey(),pc.peek().getValue()));
		}

		List<IndexEntry<Key,Value>> newEntries = new ArrayList<>();

		KeyValue<Integer, IndexEntry<Key, Value>> currentEntry = entries.next();
		int mergeStartIndex = 0;
		boolean createdNewPages = false;
		while ( pc.hasNext() && pc.peek().getKey().compareTo(maxKey) <= 0 ) {
			// hasNext not required due to maxKey restriction.
			while (currentEntry.getValue().getKey().compareTo(pc.peek().getKey()) < 0) {
				currentEntry = entries.next();
				if (createdNewPages) newEntries.add(currentEntry.getValue());
			}

			try (Writable<Long, TABPlusPage<Key, Value>> child = getWritable(currentEntry.getValue().getChildId()).orElseThrow()) {
				List<IndexEntry<Key, Value>> rekResult = insertRek(child, pc, fr);
				if (createdNewPages) newEntries.remove(newEntries.size() - 1);
				if (rekResult.size() > 1 && !createdNewPages) {
					mergeStartIndex = currentEntry.getKey();
					createdNewPages = true;
				}
				if (!createdNewPages) index.updateEntry(currentEntry.getKey(), rekResult.get(0), desc);
				else {

					newEntries.addAll(rekResult);
				}
			}
		}

		if ( !createdNewPages ) {
			return List.of(new IndexEntry<>(
				maxKey,
				pageId,
				index.computeAggregates(desc).orElseThrow()
			));
		}
		else {
			while (entries.hasNext()) newEntries.add(entries.next().getValue());

			// Here happens the merge.
			List<IndexPage<Key, Value>> mergeResult = MergeUtil.mergeIndex(index,newEntries.iterator(),mergeStartIndex,config);
			return manageResult(pageId, index, mergeResult);
		}
	}

	/**
	 * Handles insertions for leaf pages.
	 * 
	 * @param pageId
	 *            The id of the leaf page to insert into.
	 * @param leaf
	 *            The leaf page to insert into.
	 * @param pc
	 *            The values to insert.
	 * @param fr
	 * 	   		  The flight-recorder for tracking changes in TIDs
	 * @return The resulting index entries (see
	 *         {@link #insertRek(Writable, PeekableCursor, FlightRecorder)} for a detailed
	 *         description).
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> handleLeafInsert(long pageId, LeafPage<Key, Value> leaf, PeekableCursor<KeyValue<Key,Value>> pc, FlightRecorder<Value> fr)
		throws IOException {
		KeyValue<List<LeafPage<Key,Value>>, List<List<Integer>>> mergeResult = MergeUtil.mergeLeaf(leaf,pc,config);
		List<LeafPage<Key,Value>> leafInsertResults = mergeResult.getKey();
		List<List<Integer>> oldIndexes = mergeResult.getValue();
		List<IndexEntry<Key, Value>> blockIdResults = manageResult(pageId, leaf, mergeResult.getKey());

		Integer oldIndex;
		for (int block = 0; block < blockIdResults.size(); block++) {
			for (int index = 0; index < leafInsertResults.get(block).getEntryCount(); index++) {
				oldIndex = oldIndexes.get(block).get(index);

				if(oldIndex != -1 ){
					fr.moved(leafInsertResults.get(block).getEntry(index).orElseThrow(),
							new TID(pageId, oldIndex),
							new TID(blockIdResults.get(block).getChildId(), index));}
				else
					fr.inserted(leafInsertResults.get(block).getEntry(index).orElseThrow(),
							new TID(blockIdResults.get(block).getChildId(), index));

			}
		}
		return blockIdResults;
	}

	/**
	 * Handles the split of the given page. That is, the new page(s) is/are stored, and
	 * new index entries for the parent node are generated.
	 * 
	 * @param pageId
	 *            The id of the split page.
	 * @param srcPage
	 *            The page that was split.
	 * @param mergeResult
	 *            The result of the split operation (i.e., the new page)
	 * @return The new index entries for the old and the new page.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> manageResult(long pageId, TABPlusPage<Key, Value> srcPage,
		List<? extends TABPlusPage<Key,Value>> mergeResult) throws IllegalStateException, IOException {
		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();

		if ( mergeResult.size() == 1 ) {
			return List.of(
					new IndexEntry<>(
							srcPage.getMaxKey(desc).orElseThrow(),
							pageId,
							srcPage.computeAggregates(config.getValueDescription()).orElseThrow()
					)
			);
		}
		else {
			List<IndexEntry<Key, Value>> result = new ArrayList<>(mergeResult.size());

			// This is empty, if the given page was a flank member
			final OptionalLong originalNext = srcPage.getNext();


			long lastId = pageId;
			if (!originalNext.isPresent()) {
				lastId = reserveId();
				repairNextReference(srcPage.getPrev(), lastId);
			}

			result.add(new IndexEntry<>(
					srcPage.getMaxKey(desc).orElseThrow(),
					lastId,
					srcPage.computeAggregates(config.getValueDescription()).orElseThrow()
			));

			for (int i = 1; i < mergeResult.size(); i++) {
				// Link with previous page
				TABPlusPage<Key, Value> current = mergeResult.get(i);
				TABPlusPage<Key, Value> prev = mergeResult.get(i - 1);

				long myId = (originalNext.isPresent() || i < mergeResult.size() - 1) ? reserveId() : tmpFlankSequence.decrementAndGet();

				current.setPrev(OptionalLong.of(lastId));
				prev.setNext(OptionalLong.of(myId));

				// Create index entry
				result.add(new IndexEntry<>(
						current.getMaxKey(desc).orElseThrow(),
						myId,
						current.computeAggregates(config.getValueDescription()).orElseThrow()
				));

				// Write out prev
				if (lastId != pageId) {
					persist(lastId, mergeResult.get(i - 1));
				}
				lastId = myId;
			}


			TABPlusPage<Key, Value> lastPage = mergeResult.get(mergeResult.size() - 1);
			// Was not a flank page
			if (originalNext.isPresent()) {
				lastPage.setNext(originalNext);
				persist(lastId, lastPage);

				final OptionalLong toSet = OptionalLong.of(lastId);
				// Set prev pointer of next sibling
				try (Writable<Long, TABPlusPage<Key, Value>> next = getWritable(originalNext.orElseThrow()).orElseThrow()) {
					next.modify(n -> {
						n.setPrev(toSet);
						return ModResult.modified();
					});
				}
			} else {
				// Replace flank page in context
				transientFlank.remove(pageId);
				transientFlank.put(lastId, lastPage);
			}
			return result;
		}
	}

	/**
	 * Creates a flank as used by the {@link TABPlusTree}.
	 * @param fr
	 * 	   		  The flight-recorder for tracking changes in TIDs
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<FlankEntry<Key, Value>> release(FlightRecorder<Value> fr) throws IOException {
		List<FlankEntry<Key, Value>> tmpFlank = transientFlank.entrySet()
				.stream()
				.map(p -> new FlankEntry<>(p.getKey(), p.getValue()))
				.sorted(Comparator.comparingInt(fe -> fe.getPage().getLevel()))
				.collect(Collectors.toList());

		List<FlankEntry<Key, Value>> result = new ArrayList<>(tmpFlank.size());

		final IDPredictor<Key,Value> idPredictor = new IDPredictor<>(config);

		// Leaf
		{
			FlankEntry<Key, Value> leaf = tmpFlank.get(0);
			long oldID = leaf.getPredictedId();
			long leafId = originallyPredictedLeafId;
			if ( lastReserved.isPresent() && lastReserved.getAsLong() >= leafId ) {
				leafId = lastReserved.getAsLong()+1;
			}
			leaf.updatePredictedId(leafId);
			repairNextReference(leaf.getPage().getPrev(),leafId);
			result.add( leaf );
			for (int i = 0; i < leaf.getPage().asLeaf().getEntryCount(); i++) {
				fr.moved(leaf.getPage().asLeaf().getEntry(i).orElseThrow(), new TID(oldID, i), new TID(leafId, i));
			}
		}

		// Remainder
		for (int i = 1; i < tmpFlank.size(); i++) {
			FlankEntry<Key, Value> tmp = tmpFlank.get(i);

			// Create index page with all but the last child entry (i.e., the incomplete entry)
			tmp.getPage().asIndex().removeLast();

			long predictedId = idPredictor.predictId(tmp.getPage().asIndex(), result.get(i - 1).getPredictedId());

			// Repair reference
			if ( predictedId != tmp.getPredictedId() ) {
				repairNextReference(tmp.getPage().getPrev(), predictedId);
			}

			// Create real flank entry
			tmp.updatePredictedId(predictedId);
			result.add(tmp);
		}

		fr.apply(callback);
		return result;
	}

	/**
	 * Retrieves a writable instance of the page for the given id. Either from
	 * persistent or transient (i.e., right flank) pages.
	 * 
	 * @param id
	 *            The id of the page to retrieve.
	 * @return A read only instance of the page for the given id.
	 * @throws IOException
	 *             On any error accessing persistent storage.
	 */
	private Optional<Writable<Long, TABPlusPage<Key, Value>>> getWritable(long id) throws IOException {
		TABPlusPage<Key, Value> check = transientFlank.get(id);
		if ( check != null )
			return Optional.of(new TransientWritable<>(id, check));
		else
			return retrieveForModify(id);
	}

	/**
	 * Creates a new page on the given level. Also sets the link of the previous
	 * sibling if applicable.
	 * 
	 * @param level
	 *            The level of the page to create.
	 * @param prev
	 *            The id of the previous sibling.
	 * @return A new page on the given level
	 */
	private TABPlusPage<Key, Value> newPage(int level, OptionalLong prev) {
		TABPlusPage<Key, Value> result =
			TABPlusPage.create(config, level, config.getSpare());
		result.setPrev(prev);
		return result;
	}

	/**
	 * Repairs the next reference of the page with the given id.
	 * 
	 * @param pageId
	 *            The page with the broken reference.
	 * @param realNextId
	 *            The correct id of the next-reference.
	 * @throws IOException
	 *             On any error accessing persistent storage.
	 */
	private void repairNextReference(OptionalLong pageId, long realNextId) throws IOException {
		if ( !pageId.isPresent() )
			return;

		try (Writable<Long, TABPlusPage<Key, Value>> prev = retrieveForModify(pageId.getAsLong()).orElseThrow()) {
			prev.modify(p -> {
				if ( p.getNext().orElseThrow() != realNextId ) {
					p.setNext(OptionalLong.of(realNextId));
					return ModResult.modified();
				}
				else {
					return ModResult.unmodified();
				}
			});
		}
	}

	/**
	 * A {@link ReadOnly} implementation for transient (i.e., right flank)
	 * pages.
	 */
	private static final class TransientWritable<Key extends Comparable<Key>, Value> implements Writable<Long, TABPlusPage<Key, Value>> {

		/** The predicted id */
		private final long						id;

		/** The page */
		private final TABPlusPage<Key, Value>	page;

		private volatile boolean				closed	= false;

		/**
		 * Creates a new TransientReadOnly instance
		 * 
		 * @param id
		 *            The page id
		 * @param page
		 *            The page
		 */
		TransientWritable(long id, TABPlusPage<Key, Value> page) {
			this.id = id;
			this.page = page;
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
		public Long getKey() {
			return id;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void close() {
			if ( closed )
				return;
			closed = true;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public void modify(Buffer.ModifcationFunction<TABPlusPage<Key, Value>> action)
				throws IllegalStateException, IOException {

			if ( closed )
				throw new IllegalStateException("GetValue failed. ReadOnly instance already closed.");
			action.apply(page);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public <T> T get(Function<TABPlusPage<Key, Value>, T> action) throws IllegalStateException {
			if ( closed )
				throw new IllegalStateException("GetValue failed. ReadOnly instance already closed.");
			return action.apply(page);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean isDeleted() {
			return false;
		}
	}
}
