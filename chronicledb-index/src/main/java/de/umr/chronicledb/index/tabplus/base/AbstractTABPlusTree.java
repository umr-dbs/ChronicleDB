package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.index.*;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.base.TABPlusLoader.LoadResult;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.index.tabplus.visitors.*;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.container.Container;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The TABPlusTree is a B+-Tree variant optimized for append only scenarios. The
 * nodes of the tree are doubly linked on each level. Additionally, every inner
 * node is capable of storing aggregates describing the data stored in the
 * corresponding sub-tree. This allows to answer temporal aggregation queries in
 * logarithmic time. Furthermore, those aggregates may be used to accelerate
 * filter queries (see {@link #filter(Range, Predicate, Predicate)}.
 * <p>
 * This implementation provides the basic functionality of the tree. Specifics
 * regarding the query semantics in single-threaded or concurrent scenarios must
 * be provided by concrete implementations of this class.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
public abstract class AbstractTABPlusTree<Key extends Comparable<Key>, Value> implements AggregatedIndex<Key, Value>, DirectAccess<Value> {

	/**
	 * Creates a new and empty page for the given level. Depending on the given
	 * level, this is either a {@link LeafPage} or an {@link IndexPage}
	 *
	 * @param level
	 *            The level to create the page for.
	 * @param prev
	 *            The id of the previous node on the same level (if any),
	 * @param config
	 *            The tree configuration.
	 * @return A new and empty page for the given level
	 */
	static <Key extends Comparable<Key>, Value> TABPlusPage<Key, Value> newPage(int level, OptionalLong prev,
			TABPlusConfig<Key, Value> config) {
		TABPlusPage<Key, Value> result = TABPlusPage.create(config, level, config.getSpare());
		result.setPrev(prev);
		return result;
	}

	private static final IllegalArgumentException APPEND_ERROR = new IllegalArgumentException("Invalid key for append");

	private static final String                                 NAME_REGEX  = "[a-zA-Z][a-zA-Z0-9_]*";
	
	public static void checkName(String name) throws IllegalArgumentException {
		if ( !name.matches(NAME_REGEX) )
			throw new IllegalArgumentException(String.format("Illegal index name \"%s\". Must match \"%s\".",name, NAME_REGEX));
	}

	private static final Logger									log			= LogManager.getLogger();
	
	private final boolean										trace		= log.isTraceEnabled();

	private final boolean										debug		= log.isDebugEnabled();

	private final Object										closeLock	= new Object();

	private volatile boolean									closed		= false;

	private final ValueMapper<Value, Value>						plainMapper	= (v, p, i) -> v;

	//  TODO: For later use
	//	private final ValueMapper<Value, Persistent<Value>>	tidMapper	= (v, p, i) -> new Persistent<>(new TID(p, i), v);

	protected final TABPlusConfig<Key, Value>								config;

	final ContainerStorage<TABPlusPage<Key,Value>> 				storage;

	private final Container										container;

	private final Buffer<Long, TABPlusPage<Key, Value>>			buffer;

	private final IndexModificationCallback<Value>              callback;

	private final TABPlusLoader<Key, Value>						loader;

	final List<FlankEntry<Key, Value>>					rightFlank;

	private final IDPredictor<Key, Value>						idPredictor;

	Key													maxKey;
	private Key													minKey;

	final AtomicLong									modCount;

	final QueryContextHelper							queryContext = new QueryContextHelper();

	/**
	 * Creates a new TABPlusTree instance
	 *
	 * @param config
	 *            The tree configuration.
	 * @param storageConfig
	 * 			  The storage configuration.
	 * @throws IOException
	 *             On any error opening the tree or creating the underlying
	 *             files.
	 */
	protected AbstractTABPlusTree(TABPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig) throws IOException {
		this(config,storageConfig,IndexModificationCallback.noopCallback());
	}


	/**
	 * Creates a new TABPlusTree instance
	 *
	 * @param config
	 *            The tree configuration.
	 * @param storageConfig
	 * 			  The storage configuration.
	 * @param callback
	 * 			  The callback for index modifications.
	 * @throws IOException
	 *             On any error opening the tree or creating the underlying
	 *             files.
	 */
	protected AbstractTABPlusTree(TABPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig, IndexModificationCallback<Value> callback)
			throws IOException {
		checkName(config.getName());
		
		this.config = config;
		this.storage = storageConfig.createStorage(
				config.getDirectory(),
				config.getName(),
				config.getBlockFactory(),
				config.getBlockSize(),
				config.getBufferSize(),
				x -> TABPlusPage.load(config,x),
				TABPlusPage::getBlock);
		this.container = this.storage.getContainer();
		this.buffer = this.storage.getBuffer();
		this.callback = callback;
		this.idPredictor = new IDPredictor<>(config);

		try {
			this.loader = new TABPlusLoader<>(config, container);
		}
		catch (IOException ioex) {
			this.container.close();
			throw ioex;
		}

		this.rightFlank = new ArrayList<>();

		LoadResult<Key, Value> lr = loader.load();

		this.rightFlank.addAll(lr.getFlank());
		this.maxKey = lr.getMaxKey().orElse(null);
		this.minKey = lr.getMinKey().orElse(null);

		this.modCount = new AtomicLong();
	}

	/**
	 * Method for efficiently appending values to the index. This method
	 * should be overridden to support efficient appends. By default
	 * it simply calls {@link #insert(Object)}.
	 * @param value The value to append.
	 * @throws IllegalStateException
	 * 	If this operation is invoked on a closed index.
	 * @throws IOException
	 * 	On any error while performing I/O operations.
	 * @throws IllegalArgumentException
	 * 	If the value cannot be appended (i.e., the key of the element smaller than the current maximum key).
	 */
	public void append(final Value value) throws IOException, IllegalArgumentException, IllegalStateException {
		ensureOpen();
		final Key key = config.getValueDescription().getKeyFunc().apply(value);
		
		if ( trace ) {
			log.trace("Appending value: {} -> {}.", key, value);
		}

		synchronized (rightFlank) {
			// First event
			if ( maxKey == null ) {
				appendToFlank(value);
				minKey = maxKey = key;
				modCount.incrementAndGet();
			}
			// Append
			else if ( maxKey.compareTo(key) <= 0 ) {
				appendToFlank(value);
				maxKey = key;
				modCount.incrementAndGet();
			}
			else {
				throw APPEND_ERROR;
			}
		}
	}

	/**
	 * This method handles append operations (i.e. adding in-order values).
	 * @param value
	 *            The value to append.
	 * @throws IOException
	 *             On any error accessing persistent storage.
	 */
	private void appendToFlank(final Value value) throws IOException {
		FlankEntry<Key, Value> fe = rightFlank.get(TABPlusPage.LEAF_LEVEL);
		final LeafPage<Key, Value> leaf = fe.getPage().asLeaf();
		OptionalInt result = leaf.append(value, config.getValueDescription());
		if ( result.isPresent() ) {
			callback.inserted(value, new TID(fe.getPredictedId(), result.getAsInt()));
			return;

		}
		// Did not fit
		else if ( !leaf.isEmpty() ) {
			if ( debug ) {
				log.debug("Leaf overflow. Rolling over to next leaf.");
			}
			fe = rollOverFlank(TABPlusPage.LEAF_LEVEL);
			rightFlank.set(TABPlusPage.LEAF_LEVEL, fe);
			result = fe.getPage().asLeaf().append(value, config.getValueDescription());
		}

		// Notify callbacks
		if ( result.isPresent() ) {
			callback.inserted(value, new TID(fe.getPredictedId(), result.getAsInt()));
		}
		else {
			throw new IllegalArgumentException(
					String.format("Given value exceeds capacity of a leaf node. Value: %s.", value));
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void insert(Value value) throws IllegalStateException, IOException {
		insert( List.of(value).iterator(), false);
	}

	/**
	 * Inserts the given values into this {@link de.umr.chronicledb.index.tabplus.TABPlusTree}.
	 * The insertion performance greatly benefits from ordered data.
	 * @param values The values to insert.
	 * @param sorted Indicator whether the values are sorted according to the key.
	 * @throws IOException
	 * 			On any I/O-related error during insertion.
	 */
	public void insert(Iterator<Value> values, boolean sorted) throws IOException {
		ensureOpen();


		// If this is the first ever element inserted...
		if ( maxKey == null && values.hasNext() ) {
			append(values.next());
			if (sorted) while(values.hasNext()) append(values.next());
		}

		if ( !values.hasNext() )
			return;

		OutOfOrderMerger<Key, Value> merger = null;
		try {
			synchronized (rightFlank) {
				merger = getOutOfOrderMerger(config, callback, storage, createSnapshot(), sorted);
			}

			var res = merger.merge(values);

			// Successfully Merged
			synchronized (rightFlank) {
				this.queryContext.invalidate();
				this.rightFlank.clear();
				this.rightFlank.addAll(res.getFlank());
				this.minKey = this.minKey.compareTo(res.getMinMergedKey()) <= 0 ? this.minKey : res.getMinMergedKey();
				this.maxKey = this.maxKey.compareTo(res.getMaxMergedKey()) >= 0 ? this.maxKey : res.getMaxMergedKey();
				merger.close();

				// If there are values remaining in a sorted bulk merge, simply append them.
				if ( sorted ) {
					while (res.getRemaining().hasNext() ) {
						var elm = res.getRemaining().next();
						appendToFlank(elm.getValue());
						maxKey = elm.getKey();
					}
				}
				modCount.incrementAndGet();
			}
		}
		finally {
			if ( merger != null )
				merger.close();
		}
	}

	/* ************************************************
	 *
	 * /This is where all concurrency is handled
	 *
	 * ************************************************/

	/**
	 * Creates an instance of {@link AbstractOutOfOrderMerger} for out-of-order
	 * merging.
	 *
	 * @param config
	 *            The index configuration.
	 * @param storage
	 *            The storage configuration.
	 * @param snapshot
	 *            The snapshot the merger operates on.
	 * @return An instance of {@link AbstractOutOfOrderMerger} for out-of-order
	 *         merging.
	 */
	protected abstract OutOfOrderMerger<Key, Value> getOutOfOrderMerger(TABPlusConfig<Key, Value> config,
																		IndexModificationCallback<Value> callback,
																		ContainerStorage<TABPlusPage<Key, Value>> storage, TABPlusStateSnapshot<Key, Value> snapshot, boolean dataOrdered);

	/**
	 * Creates an instance of {@link AbstractQueryScope} for query processing.
	 *
	 * @param config
	 *            The index configuration.
	 * @param storage
	 *            The storage configuration.
	 * @param snapshot
	 *            The snapshot the query scope operates on.
	 * @return An instance of {@link AbstractQueryScope} for query processing.
	 */
	protected abstract AbstractQueryScope<Key, Value> createQueryScope(TABPlusConfig<Key, Value> config,
																	   ContainerStorage<TABPlusPage<Key, Value>> storage, TABPlusStateSnapshot<Key, Value> snapshot);


	/**
	 * @return A snapshot of the current state of the tree. This snapshot
	 *         contains a copy of the right flank.
	 */
	private TABPlusStateSnapshot<Key, Value> createSnapshot() {
		List<FlankEntry<Key, Value>> flankCopy = new ArrayList<>();
		for (FlankEntry<Key, Value> fe : rightFlank) {
			flankCopy.add(new FlankEntry<>(fe.getPredictedId(), fe.getPage().copy(config.getBlockFactory())));
		}
		return new TABPlusStateSnapshot<>(getKeyRange().orElseThrow(), modCount.get(), flankCopy);
	}

	/**
	 * Persists the page at the given level and anchors it in the parent tree
	 * level. This method handles growth of the tree as well as rolling over
	 * full nodes. This method recursively processes the tree bottom-up and adds
	 * finished (i.e. full) nodes to the given flushQueue.
	 * 
	 * @param level
	 *            The tree-level to roll over.
	 * @throws IOException
	 *            On any I/O error writing out old flank pages.
	 */
	private FlankEntry<Key, Value> rollOverFlank(int level) throws IOException {
		final FlankEntry<Key, Value> fe = rightFlank.get(level);
		final TABPlusPage<Key, Value> page = fe.getPage();
		final AggregationValues<Value> aggregates = fe.computeAggregates(config.getValueDescription());

		final long id = container.reserve();
		final long nextId = idPredictor.predictNextId(id, level, rightFlank);

		if ( debug ) {
			log.debug("Rolling over level-{} page. Actual ID={}, predicted next ID={}.", level, id, nextId);
		}

		page.setNext(OptionalLong.of(nextId));
		container.update(id, page.getBlock());

		if ( id != fe.getPredictedId() ) {
			log.info("Predicted id ({}) and actual id ({}) mismatch (level{}). Repairing reference in previous node.",
					fe.getPredictedId(), id, level);
			repairReference(page.getPrev(), id);

			if ( page.isLeaf() ) {
				for ( int i = 0; i < page.asLeaf().getEntryCount(); i++) {
					callback.moved(page.asLeaf().getEntry(i).orElseThrow(), new TID(fe.getPredictedId(),i), new TID(id,i));
				}
			}
		}

		final IndexEntry<Key, Value> entry = new IndexEntry<>(maxKey, id, aggregates);

		// New root
		if ( level + 1 == rightFlank.size() ) {
			if ( debug ) {
				log.debug("New root node at level {}.", level + 1);
			}
			IndexPage<Key, Value> root = newPage(level + 1, OptionalLong.empty(), config).asIndex();
			root.append(entry, config.getValueDescription());

			long rootId = idPredictor.predictId(root, nextId);
			FlankEntry<Key, Value> rootEntry = new FlankEntry<>(rootId, root);
			rightFlank.add(rootEntry);

			// Write flank if we have a new root
			try {
				loader.writeFlank(rightFlank);
			}
			catch (IOException ioex) {
				throw new WrappingIOException(ioex);
			}
		}
		// Attach
		else {
			final FlankEntry<Key, Value> pe = rightFlank.get(level + 1);
			final IndexPage<Key, Value> parent = pe.getPage().asIndex();
			if ( !parent.append(entry, config.getValueDescription()).isPresent() )
				throw new IllegalStateException("Tried to call append on full index node. This should not happen.");

			if ( pe.getPage().asIndex().isFull(config.getValueDescription()) ) {
				rightFlank.set(level + 1, rollOverFlank(level + 1));
			}
		}

		return new FlankEntry<>(nextId, newPage(level, OptionalLong.of(id), config));
	}

	/**
	 * Fixes the next/previous neighbor linking of nodes, if an id was
	 * mispredicted.
	 * 
	 * @param pageId
	 *            The id of the page to repair the reference in.
	 * @param realNextId
	 *            The corrected next-id.
	 * @throws IOException
	 *             On any error accessing persistent storage.
	 */
	private void repairReference(OptionalLong pageId, long realNextId) throws IOException {
		if ( !pageId.isPresent() )
			return;

		try (Managed<Long, TABPlusPage<Key, Value>> prev = buffer.get(pageId.getAsLong()).orElseThrow()) {
			prev.modify(p -> {
				p.setNext(OptionalLong.of(realNextId));
				return ModResult.modified();
			});
		}
	}

	public static class TABPlusIndexEntry<Key extends Comparable<Key>, Value> {

		private final long pageId;
		private final Range<Key> keyRange;
		private final AggregationValues<Value> aggregates;

		public TABPlusIndexEntry(long pageId, Range<Key> keyRange, AggregationValues<Value> aggregates) {
			this.pageId = pageId;
			this.keyRange = keyRange;
			this.aggregates = aggregates;
		}

		public long getPageId() {
			return pageId;
		}

		public Range<Key> getKeyRange() {
			return keyRange;
		}

		public AggregationValues<Value> getAggregates() {
			return aggregates;
		}

		@Override
		public String toString() {
			return "TABPlusIndexEntry{" +
					"pageId=" + pageId +
					", keyRange=" + keyRange +
					", aggregates=" + aggregates +
					'}';
		}
	}

	public <E> Cursor<E> visitTree(final TreeIndexVisitor<TABPlusIndexEntry<Key,Value>,Value,E> visitor) {
		ensureOpen();
		return getKeyRange()
				.map( r -> queryContext.get(r).orElseThrow())
				.map( s -> runVisitor(s,visitor) )
				.orElse(Cursor.emptyCursor());
	}

	private <E> Cursor<E> visitTree(final Range<Key> keyRange, final TreeIndexVisitor<TABPlusIndexEntry<Key,Value>,Value,E> visitor) {
		ensureOpen();
		return queryContext.get(keyRange)
				.map( s -> runVisitor(s,visitor) )
				.orElse(Cursor.emptyCursor());
	}

	private <E> Cursor<E> runVisitor( AbstractQueryScope<Key,Value> scope, TreeIndexVisitor<TABPlusIndexEntry<Key,Value>,Value,E> v) {
		return new VisitorCursor<>(
				config.getValueDescription(),
				scope,
				v
		);
	}

	public <E> Cursor<E> visitTree(final TreeIndexForwardVisitor<TABPlusIndexEntry<Key,Value>, Key, Value, E> visitor) {
		ensureOpen();
		return getKeyRange()
				.map( r -> queryContext.get(r).orElseThrow())
				.map( s -> runVisitor(s,visitor) )
				.orElse(Cursor.emptyCursor());
	}

	private <E> Cursor<E> visitTree(final Range<Key> keyRange, final TreeIndexForwardVisitor<TABPlusIndexEntry<Key,Value>, Key, Value, E> visitor) {
		ensureOpen();
		return queryContext.get(keyRange)
				.map( s -> runVisitor(s,visitor) )
				.orElse(Cursor.emptyCursor());
	}

	private <E> Cursor<E> runVisitor( AbstractQueryScope<Key,Value> scope, TreeIndexForwardVisitor<TABPlusIndexEntry<Key,Value>,Key,Value,E> v) {
		return new ForwardVisitorCursor<>(
				config.getValueDescription(),
				scope,
				v
		);
	}

	/*
	 * 
	 * QUERIES
	 *
	 */

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Range<Key>> getKeyRange() {
		return maxKey != null ? Optional.of(new Range<>(minKey, maxKey, true, true)) : Optional.empty();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Value> get(TID id) throws IOException {

		var qc = getKeyRange().map(kr ->
			queryContext.get(kr).orElseThrow()
		);

		if ( !qc.isPresent() )
			return Optional.empty();

		var po = qc.get().getReadOnly(id.getBlockId());

		if ( !po.isPresent() )
			return Optional.empty();

		try ( var p = po.get() ) {
			return p.getValue().asLeaf().getEntry(id.getIndex());
		}
	}

	@Override
	public Cursor<Value> scan() throws IllegalStateException {
		return visitTree(new ScanForwardVisitor<>());
	}

	@Override
	public Cursor<Value> scan(Range<Key> range) throws IllegalStateException {
		var v = new ScanKeyRangeForwardVisitor<>(
				range,
				config.getValueDescription().getKeyFunc());
		return visitTree(range, v);
	}

	@Override
	public Cursor<Value> filter(Predicate<Value> predicate) throws IllegalStateException, IOException {
		return visitTree(new FilterScanForwardVisitor<>(predicate));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Cursor<Value> filter(final Range<Key> keyRange, Predicate<Value> predicate)
			throws IllegalStateException {
		var v = new FilterKeyRangeForwardVisitor<>(
				keyRange,
				config.getValueDescription().getKeyFunc(),
				predicate);
		return visitTree(keyRange, v);
	}

	/* ********************************************************************
	 * 
	 * AGGREGATED INDEX STUFF
	 * 
	 * ********************************************************************/

	/**
	 * {@inheritDoc}
	 */
	@SuppressWarnings("unchecked")
	@Override
	public AggregationValues<Value> getAggregates(Range<Key> keyRange, final List<Aggregate<Value, ?, ?>> aggregates)
			throws IOException {
		ensureOpen();

		if ( debug ) {
			log.debug("Computing aggregates. Key-Range: {}, aggregates: {}.", keyRange,
					aggregates.stream().map(Aggregate::getId).collect(Collectors.toList()));
		}

		// Aggregates are materialized
		if ( aggregates.stream().allMatch(agg -> config.getValueDescription().getAggregationConfig().contains(agg)) ) {
			var oscope = queryContext.get(keyRange);

			if ( !oscope.isPresent() )
				return AggregationValues.empty(aggregates);
			else
				return getAggregateValues(oscope.get(), keyRange).extract(aggregates);
		}
		// Scan
		else {
			try (Cursor<Value> sc = scan(keyRange).open()) {
				return AggregationValues.create(aggregates, sc);
			}
		}
	}

	/**
	 * Retrieves all persistent aggregates for the given key-range.
	 * 
	 * @param scope
	 *            The query scope.
	 * @param keyRange
	 *            The key-range to retrieve the aggregates for.
	 * @return The values of all persistent aggregates for the given key-range.
	 * @throws IOException
	 *             On any I/O error.
	 */
	private AggregationValues<Value> getAggregateValues(AbstractQueryScope<Key, Value> scope, Range<Key> keyRange)
			throws IOException {
		final var v = new TemporalAggregationVisitor<>(keyRange, config.getValueDescription());
		try ( var c = runVisitor(scope,v).open() ) {
			return c.next();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	public Cursor<Value> filter(final Range<Key> keyRange, final Predicate<Value> predicate,
			final Predicate<AggregationValues<Value>> treePredicate) {
		var v = new SMAFilterVisitor<>(
				keyRange,
				config.getValueDescription().getKeyFunc(),
				predicate,
				treePredicate);
		return visitTree(keyRange, v);
	}

	/*
	 * 
	 * AUX
	 * 
	 */

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() throws IOException {
		synchronized (closeLock) {
			if ( closed )
				return;
			closed = true;
			buffer.close();
			container.close();
			loader.writeFlank(rightFlank);
			loader.close();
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
	 * Ensures that the container is open.
	 * 
	 * @throws IllegalStateException
	 *             If this container is closed already.
	 */
	void ensureOpen() {
		if ( closed )
			throw new IllegalStateException("Operation not permitted on closed TABPlusTree.");
	}

	/*
	 * 
	 * INNER CLASSES
	 * 
	 */

	/**
	 * Maps a value to another type.
	 * 
	 * @param <Value>
	 *            The value type.
	 * @param <T>
	 *            The target type.
	 */
	private interface ValueMapper<Value, T> {

		/**
		 * Maps the given value to the target type
		 * 
		 * @param value
		 *            The value to map.
		 * @param pageId
		 *            The id of the page containing value.
		 * @param pageIndex
		 *            The index of value within the page.
		 * @return The mapped value.
		 */
		T map(Value value, long pageId, int pageIndex);
	}


	class QueryContextHelper {

		private AbstractQueryScope<Key,Value> scope;

		/**
		 * Tells that the current scope is no longer valid due to a merge of OOO-data.
		 */
		public void invalidate() {
			scope = null;
		}

		/**
		 * Returns the context for a query. Therefore a {@link AbstractQueryScope
		 * query scope} and the corresponding out-of-order results are generated in
		 * one atomic operation.
		 *
		 * @param keyRange
		 *            The key-range of the query.
		 * @return The context a query is evaluated on.
		 */
		public Optional<AbstractQueryScope<Key,Value>> get(Range<Key> keyRange) {
			synchronized (rightFlank) {
				// No entries
				if ( maxKey == null )
					return Optional.empty();

				if ( scope == null || !isValidForQuery(scope, keyRange) ) {
					TABPlusStateSnapshot<Key, Value> snapshot = createSnapshot();
					scope = createQueryScope(config, storage, snapshot);
				}
				return Optional.of(scope);
			}
		}

		/**
		 * Checks if the given snapshot may be used for queries with the given
		 * key-range.
		 *
		 * @param scope
		 *            The scope to check.
		 * @param queryRange
		 *            The query range to check.
		 * @return <code>true</code> if the given snapshot can be used for queries
		 *         with the given key range, <code>false</code> otherwise.
		 */
		private boolean isValidForQuery(AbstractQueryScope<Key, Value> scope, Range<Key> queryRange) {
			return (scope.getSnapshot().getModCount() == modCount.get()
					|| scope.getSnapshot().getKeyRange().getUpper().compareTo(queryRange.getUpper()) > 0
			);
		}
	}
}
