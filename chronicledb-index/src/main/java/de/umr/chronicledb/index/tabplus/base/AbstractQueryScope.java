package de.umr.chronicledb.index.tabplus.base;

import java.io.IOException;
import java.util.Optional;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;

/**
 * Captures the state of the index at the time a query was issued. Typically, an
 * implementation of this class is weaved with an implementation of
 * {@link AbstractBulkOutOfOrderMerger} to ensure query semantics.
 * <p>
 * Implementors must provide a method for accessing a page of the primary index
 * in a read-only fashion.
 */
public abstract class AbstractQueryScope<Key extends Comparable<Key>, Value> extends BaseTreeScope<Key, Value> {

	/** The physical root node */
	private final TABPlusPage<Key, Value> root;

	private final IndexEntry<Key,Value> rootEntry;

	/**
	 * Creates a new AbstractQueryScope instance
	 * @param config The tree configuration
	 * @param snapshot The snapshot this scope is based on.
	 */
	protected AbstractQueryScope(TABPlusConfig<Key, Value> config, TABPlusStateSnapshot<Key, Value> snapshot) {
		super(config, snapshot);
		this.root = transientFlank.get(getRootId());
		this.rootEntry = createRootIndexEntry(config.getValueDescription(), getRootId(), snapshot.getKeyRange().getUpper(), root);
	}
	
	/**
	 * Retrieves a read-only version of the page with the given id.
	 * @param id The id of the page to retrieve.
	 * @return A read-only version of the page with the given id.
	 * @throws IOException On any I/O error.
	 */
	protected abstract Optional<ReadOnly<Long, TABPlusPage<Key, Value>>> retrieve( long id ) throws IOException;

	/**
	 * @return Read only access to the root page
	 */
	public ReadOnly<Long, TABPlusPage<Key, Value>> getRootReadOnly() {
		return new TransientReadOnly<>(getRootId(), root);
	}
	
	/**
	 * Retrieves a read only instance of the page for the given id. Either from
	 * persistent or transient (i.e., right flank) pages.
	 * 
	 * @param id
	 *            The id of the page to retrieve.
	 * @return A read only instance of the page for the given id.
	 * @throws IOException
	 *             On any error accessing persistent storage.
	 */
	public Optional<ReadOnly<Long, TABPlusPage<Key, Value>>> getReadOnly(long id) throws IOException {
		TABPlusPage<Key, Value> check = transientFlank.get(id);
		if ( check != null )
			return Optional.of(new TransientReadOnly<>(id, check));
		else
			return retrieve(id);
	}

	/**
	 * @return And index entry describing the tree root.
	 */
	public IndexEntry<Key,Value> getRootIndexEntry() {
		return rootEntry;
	}

	private static <Key extends Comparable<Key>, Value> IndexEntry<Key, Value> createRootIndexEntry(TABPlusIndexValueDescription<Key,Value> vd, long id, Key maxKey, TABPlusPage<Key,Value> rootPage ) {
		AggregationValues<Value> avs = null;

		if ( rootPage.isIndex() ) {
			IndexPage<Key,Value> ip = rootPage.asIndex();
			avs = vd.getAggregationConfig().empty();
			for ( var ieiter = ip.iterateEntries(vd); ieiter.hasNext(); ) {
				var ie = ieiter.next();
				avs = avs.merge(ie.getAggregates());
			}
		}
		else {
			LeafPage<Key,Value> lp = rootPage.asLeaf();
			avs = lp.computeAggregates(vd).orElseGet( () -> vd.getAggregationConfig().empty() );
		}
		return new IndexEntry<>(maxKey, id, avs);
	}
}
