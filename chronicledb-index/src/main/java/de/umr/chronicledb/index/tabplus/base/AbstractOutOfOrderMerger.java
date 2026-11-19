package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage.SplitResult;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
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
 * index. This implementation is slower than the {@link AbstractBulkOutOfOrderMerger}, since
 * it inserts elements one by one. However, in contrast it does not rely on a specific order
 * of the elements to merge. Typically, an implementation of this class is weaved with an
 * implementation of {@link AbstractQueryScope} to ensure query semantics.
 * <p>
 * Implementors must provide implementations for reserving ids on persistent
 * storage and retrieving pages for modification.
 */
public abstract class AbstractOutOfOrderMerger<Key extends Comparable<Key>, Value> extends BaseTreeScope<Key, Value>
	implements OutOfOrderMerger<Key,Value> {

	private static final Logger log = LogManager.getLogger();

	/** The tree configuration */
	private final TABPlusConfig<Key, Value>	config;

	/** The callback to commit the changes to */
	private final IndexModificationCallback<Value> callback;

	private final AtomicLong tmpFlankSequence = new AtomicLong(Long.MAX_VALUE);

	private OptionalLong lastReserved = OptionalLong.empty();

	private long originallyPredictedLeafId;

	protected AbstractOutOfOrderMerger(TABPlusConfig<Key, Value> config,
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

	private long reserveId() throws IOException {
		long result = doReserveId();
		this.lastReserved = OptionalLong.of(result);
		return result;
	}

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

	/**
	 * Retrieves a writable instance of the page with the given id.
	 * 
	 * @param id
	 *            The id of the page.
	 * @return A writable instance of the page with the given id.
	 * @throws IOException On any I/O error retrieving the page.
	 */
	protected abstract Optional<Writable<Long, TABPlusPage<Key, Value>>> retrieveForModify(long id) throws IOException;

	/**
	 * Closes this merge context and releases any resource acquired during
	 * merge.
	 */
	public abstract void close();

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
	public final Result<Key,Value> merge(Iterator<Value> entries) throws IOException {
		log.debug("Merging out-of-order items.");

		var fr = new FlightRecorder<Value>();

		// We temporary change the id's of the flank
		tmpFlankSequence.set(Long.MAX_VALUE);
		long oldFlankId = getRootId();
		long nextId = tmpFlankSequence.decrementAndGet();
		TABPlusPage<Key,Value> flankPage = transientFlank.remove(oldFlankId);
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


		var mc = new MapperCursor<>(Cursor.wrap(entries), (v) -> new KeyValue<>(config.getValueDescription().getKeyFunc().apply(v),v)).open();

		Key minKey = null, maxKey = null;
		while (mc.hasNext()) {
			var n = mc.next();
			if ( minKey == null || minKey.compareTo(n.getKey()) > 0 )
				minKey = n.getKey();
			if ( maxKey == null || maxKey.compareTo(n.getKey()) < 0 )
				maxKey = n.getKey();

			merge(n,fr);
		}
		return new Result<>(minKey,maxKey, release(fr),mc);
	}

	/**
	 * Merges a single value into the tree.
	 * 
	 * @param element
	 *            The values to merge.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private void merge(KeyValue<Key,Value> element, FlightRecorder<Value> fl) throws IOException {

		try ( Writable<Long, TABPlusPage<Key, Value>> root = getWritable(getRootId()).orElseThrow() ) {
			if (log.isTraceEnabled())
				log.trace("Merging item {}.", element);

			// Insert value
			List<IndexEntry<Key, Value>> result = insertRek(root, element, fl);

			// Tree grows
			if (result.size() > 1) {
				IndexPage<Key, Value> newRoot = newPage(transientFlank.size(), OptionalLong.empty()).asIndex();
				result.forEach( ie -> newRoot.append(ie,config.getValueDescription()));
				log.debug("Tree grew due to out-of-order merge. New root at level {}.", newRoot.getLevel());
				long newRootId = tmpFlankSequence.decrementAndGet();
				transientFlank.put(newRootId, newRoot);
				setRootId(newRootId);
			}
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
	 * @param element
	 *            The value to insert.
	 * @param fl
	 * 			  The flight-recorder for tracking changes in TIDs
	 * @return The resulting index entries.
	 */
	private List<IndexEntry<Key, Value>> insertRek(Writable<Long, TABPlusPage<Key, Value>> page, KeyValue<Key,Value> element, FlightRecorder<Value> fl) throws IOException {

		List<IndexEntry<Key, Value>> result = new ArrayList<>();

		page.modify(p -> {
			if ( p.isLeaf() ) {
				result.addAll(handleLeafInsert(page.getKey(), p.asLeaf(), element, fl));
			}
			else {
				result.addAll(handleIndexInsert(page.getKey(), p.asIndex(), element, fl));
			}
			return ModResult.modified();
		});
		return result;
	}

	/**
	 * Handles insertions for inner nodes aka. index pages.
	 * 
	 * @param pageId
	 *            The id of the index page to insert into.
	 * @param index
	 *            The index page to insert into.
	 * @param element
	 *            The values to insert.
	 * @param fl
	 * 			  The flight-recorder for tracking changes in TIDs
	 * @return The resulting index entries (see
	 *         {@link #insertRek(Writable, KeyValue, FlightRecorder)} for a detailed
	 *         description).
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> handleIndexInsert(long pageId, IndexPage<Key, Value> index, KeyValue<Key,Value> element, FlightRecorder<Value> fl) throws IOException {
		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();

		final Key maxKey = index.getMaxKey(desc).map( ik -> ik.compareTo(element.getKey()) < 0 ? element.getKey() : ik  ).orElseThrow();
		final KeyValue<Integer, IndexEntry<Key, Value>> ekv = index.findFirstWithIndex(element.getKey(),desc)
				.orElseGet(  () -> index.getLastChildWithIndex(desc).orElseThrow() );


		List<IndexEntry<Key, Value>> rekResult;
		try (Writable<Long, TABPlusPage<Key, Value>> child = getWritable(ekv.getValue().getChildId()).orElseThrow()) {
			 rekResult = insertRek(child, element, fl);
		}

		index.updateEntry(ekv.getKey(),rekResult.get(0),desc);
		// No child split
		if ( rekResult.size() == 1 ) {
			return List.of(new IndexEntry<>(
					maxKey,
					pageId,
					index.computeAggregates(desc).orElseThrow()
			));
		}
		// Child split, enough space here
		else if ( index.insertAtPosition(ekv.getKey() + 1,rekResult.get(1),desc).isPresent() ) {
			return List.of(new IndexEntry<>(
					maxKey,
					pageId,
					index.computeAggregates(desc).orElseThrow()
			));
		}
		// Child split and split here
		else {
			SplitResult<Key,Value> sr = index.split(config);
			IndexEntry<Key,Value> newEntry = rekResult.get(1);

			final boolean oldEntryStayedInOldPage = ekv.getKey() < index.getEntryCount();

			// Insert as right sibling of old entry
			if (newEntry.getKey().compareTo(sr.getSeparator()) <= 0) {
				// Store in this page if its separator key is greater or equal to the child's new sibling.
				index.insertAtPosition(ekv.getKey() + 1, newEntry, desc).orElseThrow(() -> new IllegalStateException("Insufficient space after split."));
			} else {
				// When the old entry stayed in the old page (=> it's the last entry in this page),
				// the new entry needs to be the first entry of this page's sibling.
				// When the old entry was moved to this page's new sibling,
				// the new entry needs to be stored right next to it.
				final int insertPosition = oldEntryStayedInOldPage ? 0 : ekv.getKey() - index.getEntryCount() + 1;
				sr.getNewPage().asIndex().insertAtPosition(insertPosition, newEntry, desc).orElseThrow(() -> new IllegalStateException("Insufficient space after split."));
			}

			return manageSplit(pageId, index, sr);
		}
	}

	/**
	 * Handles insertions for leaf pages.
	 * 
	 * @param pageId
	 *            The id of the leaf page to insert into.
	 * @param leaf
	 *            The leaf page to insert into.
	 * @param element
	 *            The value to insert.
	 * @param fl
	 * 	 		  The flight-recorder for tracking changes in TIDs
	 * @return The resulting index entries (see
	 *         {@link #insertRek(Writable, KeyValue, FlightRecorder)} for a detailed
	 *         description).
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> handleLeafInsert(long pageId, LeafPage<Key, Value> leaf, KeyValue<Key,Value> element, FlightRecorder<Value> fl)
		throws IOException {
		final TABPlusIndexValueDescription<Key,Value> desc =  config.getValueDescription();
		Key maxKey = leaf.getMaxKey(desc).map( mk -> mk.compareTo(element.getKey()) < 0 ? element.getKey() : mk ).orElse(element.getKey());

		// Fits
		OptionalInt result = leaf.insert(element.getValue(), desc);
		if ( result.isPresent()) {
			int index = result.getAsInt();
			fl.inserted(element.getValue(), new TID(pageId,index));
			index++;
			for (; index < leaf.getEntryCount(); index++) {
				fl.moved(leaf.getEntry(index).orElseThrow(), new TID(pageId, index-1), new TID(pageId, index));
			}
			return List.of(new IndexEntry<>(
					maxKey,
					pageId,
					leaf.computeAggregates(desc).orElseThrow() ));
		}
		// Split
		else {
			SplitResult<Key, Value> sr = leaf.split(config);
			// Append new Value
			int insertIndex;
			if (element.getKey().compareTo(sr.getSeparator()) <= 0) {
				insertIndex = leaf.insert(element.getValue(), desc).orElseThrow(() -> new IllegalArgumentException("Insufficient space after split."));
			} else {
				insertIndex = leaf.getEntryCount() + sr.getNewPage().asLeaf().insert(element.getValue(), desc).orElseThrow(() -> new IllegalArgumentException("Insufficient space after split."));
			}
			var ies = manageSplit(pageId, leaf, sr);

			for (int i = 0; i < leaf.getEntryCount() + sr.getNewPage().getEntryCount(); i++) {
				long pId = i < leaf.getEntryCount() ? ies.get(0).getChildId() : ies.get(1).getChildId();
				int idx = i < leaf.getEntryCount() ? i : i - leaf.getEntryCount();
				Value cv = i < leaf.getEntryCount() ? leaf.getEntry(idx).orElseThrow() : sr.getNewPage().asLeaf().getEntry(idx).orElseThrow();


				if (i == insertIndex) {
					fl.inserted(cv, new TID(pId, idx));
				} else {
					int oldIdx = i < insertIndex ? i : i - 1;
					fl.moved(cv, new TID(pageId, oldIdx), new TID(pId, idx));
				}
			}
			return ies;
		}
	}

	/**
	 * Handles the split of the given page. That is, the new page(s) is/are stored, and
	 * new index entries for the parent node are generated.
	 * 
	 * @param pageId
	 *            The id of the split page.
	 * @param srcPage
	 *            The page that was split.
	 * @param sr
	 *            The result of the split operation (i.e., the new page)
	 * @return The new index entries for the old and the new page.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private List<IndexEntry<Key, Value>> manageSplit(long pageId, TABPlusPage<Key, Value> srcPage, SplitResult<Key,Value> sr) throws IllegalStateException, IOException {
		final TABPlusIndexValueDescription<Key, Value> desc = config.getValueDescription();

		// This is empty, if the given page was a flank member
		final OptionalLong originalNext = srcPage.getNext();

		long oldId = pageId;
		if (!originalNext.isPresent()) {
			oldId = reserveId();
			repairNextReference(srcPage.getPrev(), oldId);
		}

		long newId = originalNext.isPresent() ? reserveId() : tmpFlankSequence.decrementAndGet();
		TABPlusPage<Key,Value> newPage = sr.getNewPage();

		srcPage.setNext(OptionalLong.of(newId));

		newPage.setPrev(OptionalLong.of(oldId));
		newPage.setNext(originalNext);

		// Was not a flank page
		if ( originalNext.isPresent() ) {
			persist(newId, newPage);
			final OptionalLong toSet = OptionalLong.of(newId);
			// Set prev pointer of next sibling
			try (Writable<Long, TABPlusPage<Key, Value>> next = getWritable(originalNext.orElseThrow()).orElseThrow()) {
				next.modify(n -> {
					n.setPrev(toSet);
					return ModResult.modified();
				});
			}
		}
		else {
			persist(oldId, srcPage);
			// Replace flank page in context
			transientFlank.remove(pageId);
			transientFlank.put(newId, newPage);
		}
		return List.of(
				new IndexEntry<>(
						sr.getSeparator(),
						oldId,
						srcPage.computeAggregates(config.getValueDescription()).orElseThrow()
				),
				new IndexEntry<>(
						newPage.getMaxKey(desc).orElseThrow(),
						newId,
						newPage.computeAggregates(config.getValueDescription()).orElseThrow()
				)
		);
	}

	/**
	 * Creates a flank as used by the {@link TABPlusTree}.
	 * @param fr
	 * 	  		  The flight-recorder for tracking changes in TIDs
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
