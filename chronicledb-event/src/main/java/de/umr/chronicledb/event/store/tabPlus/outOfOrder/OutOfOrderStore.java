package de.umr.chronicledb.event.store.tabPlus.outOfOrder;

import de.umr.chronicledb.index.AggregatedIndex;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.Iterator;

/**
 * An out-of-order store swallows values that do not arrive in key-order at the
 * {@link AbstractTABPlusTree}. It provides equivalent methods for querying the
 * stored data. Additionally, the data can be queried for merges in ascending
 * key-order using the {@link #merge()} method.
 * <p>
 * Implementations of this interface do not account for concurrent access. This
 * is handled by the corresponding {@link AbstractTABPlusTree}. However, the
 * results returned by one of the query methods (especially cursors), must
 * remain valid independent of subsequent insert or merge operations.
 */
public interface OutOfOrderStore<Key extends Comparable<Key>, Value> extends AggregatedIndex<Key, Value> {


	/**
	 * Context for merging data from the out-of-order store into the primary
	 * index. The two close methods ({@link #closeFailure()}, {@link #closeSuccess()}
	 * indicate whether the merge was successful or not.
	 * In case of a successful merge, all the data that was provided by this context's
	 * {@link #iterate()} MUST NOT be returned by any of the query methods anymore
	 * (i.e., must be discarded). Otherwise, the data must be kept and considered in
	 * queries.
	 * @param <Value> The value type.
	 */
	interface MergeContext<Value> extends AutoCloseable {

		/**
		 * Closes this context, signaling a failed merge.
		 */
		void closeFailure() throws IOException;

		/**
		 * Default close method. Behaves the same as {@link #closeFailure()}
		 */
		default void close() throws IOException {
			closeFailure();
		}

		/**
		 * Closes this context, signaling a successful merge.
		 */
		void closeSuccess() throws IOException;

		Iterator<Value> iterate() throws IOException;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	void insert(Value value) throws IllegalStateException, IOException, BufferOverflowException;

	/**
	 * @return <code>true</code> if the content of this out-of-order store must
	 *         be merged when the primary index is closed (e.g., due to
	 *         in-memory storage only), <code>false</code> otherwise.
	 */
	boolean mergeOnClose();

	/**
	 * @return The context providing all values to be merged into the primary index.
	 */
	MergeContext<Value> merge();

	/**
	 * @return <code>true</code> if the elements returned by {@link #merge()} are in ascending Key order, <code>false</code> otherwise.
	 */
	boolean isMergeCursorOrdered();
}
