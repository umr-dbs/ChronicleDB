package de.umr.chronicledb.index.tabplus;

import java.io.IOException;
import java.util.Optional;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.base.*;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;

/**
 * This is a basic implementation of the {@link AbstractTABPlusTree} for single-threaded
 * environments. The behaviour when used concurrently by multiple threads is undefined.
 */
public final class TABPlusTree<Key extends Comparable<Key>, Value> extends AbstractTABPlusTree<Key, Value> {

	/**
	 * Creates a new TABPlusTree instance based on the given config.
	 * @param config The tree configuration.
	 * @param storageConfig The storage configuration.
	 * @throws IOException  On any I/O error while creating/loading the tree.
	 */
	public TABPlusTree(TABPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig) throws IOException {
		super(config, storageConfig);
	}

	/**
	 * Creates a new TABPlusTree instance based on the given config.
	 * @param config The tree configuration.
	 * @param storageConfig The storage configuration.
	 * @param callback The callback for index modifications.
	 * @throws IOException  On any I/O error while creating/loading the tree.
	 */
	public TABPlusTree(TABPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig, IndexModificationCallback<Value> callback) throws IOException {
		super(config, storageConfig,callback);
	}

	
	/**
	 * {@inheritDoc}
	 */
	@Override
	protected OutOfOrderMerger<Key, Value> getOutOfOrderMerger(
		final TABPlusConfig<Key, Value> config,
		final IndexModificationCallback<Value> callback,
		final ContainerStorage<TABPlusPage<Key, Value>> sc,
		final TABPlusStateSnapshot<Key, Value> snapshot,
		boolean dataOrdered) {

		if ( dataOrdered )
			return new AbstractBulkOutOfOrderMerger<>(config, snapshot, callback) {

				@Override
				protected long doReserveId() throws IOException {
					return sc.getContainer().reserve();
				}

				@Override
				protected void persist(long id, TABPlusPage<Key, Value> page) throws IOException {
					sc.getContainer().update(id, page.getBlock());
				}

				@Override
				protected void flush(long id) throws IOException {
					sc.getBuffer().flush(id);
				}

				@Override
				protected Optional<Writable<Long, TABPlusPage<Key, Value>>> retrieveForModify(long id) throws IOException {
					return sc.getBuffer().getWritableInstance(id);
				}

				@Override
				public void close() {
					// Nothing to do
				}
			};
		else
			return new AbstractOutOfOrderMerger<>(config,snapshot,callback) {
				@Override
				protected long doReserveId() throws IOException {
					return sc.getContainer().reserve();
				}

				@Override
				protected void persist(long id, TABPlusPage<Key, Value> page) throws IOException {
					sc.getContainer().update(id, page.getBlock());
				}

				@Override
				protected Optional<Writable<Long, TABPlusPage<Key, Value>>> retrieveForModify(long id) throws IOException {
					return sc.getBuffer().getWritableInstance(id);
				}

				@Override
				public void close() {
					// Nothing to do
				}
			};
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected AbstractQueryScope<Key, Value> createQueryScope(
		final TABPlusConfig<Key, Value> config,
		final ContainerStorage<TABPlusPage<Key, Value>> sc,
		final TABPlusStateSnapshot<Key, Value> snapshot) {
		return new AbstractQueryScope<>(config, snapshot) {

			@Override
			protected Optional<ReadOnly<Long, TABPlusPage<Key, Value>>> retrieve(long id) throws IOException {
				return sc.getBuffer().getReadOnlyInstance(id);
			}
		};
	}

}
