package de.umr.chronicledb.index.concurrent.tabplus;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.concurrent.storage.ConcurrentContainerStorageConfig;
import de.umr.chronicledb.index.storage.ContainerStorage;
import de.umr.chronicledb.index.tabplus.base.*;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;

/**
 * This is a concurrent implementation of the {@link AbstractTABPlusTree}. This
 * implementation allows only a single thread calling the
 * {@link #insert(Object)} method at a time. However, concurrent queries are
 * possible. Also long-runnning out-of-order merges do not block queries. This
 * is achieved with some sort of snapshot isolation. Every page that is to be
 * modified by the merge is copied for read-only access.
 * <p>
 * Note that while an out-of-order merge is in progress, no regular inserts are
 * permitted.
 */
public final class ConcurrentTABPlusTree<Key extends Comparable<Key>, Value> extends AbstractTABPlusTree<Key, Value> {

	private volatile ConcurrentHashMap<Long, TABPlusPage<Key, Value>> snapshots = new ConcurrentHashMap<>();
	private final Object rootLock = new Object();

	/**
	 * Creates a new ConcurrentTABPlusTree instance
	 * @param config The tree configuration.
	 * @param storageConfig The storage configuration.
	 * @throws IOException On any I/O error.
	 */
	public ConcurrentTABPlusTree(TABPlusConfig<Key, Value> config, ConcurrentContainerStorageConfig storageConfig) throws IOException {
		this(config, storageConfig, IndexModificationCallback.noopCallback());
	}

	/**
	 * Creates a new ConcurrentTABPlusTree instance
	 * @param config The tree configuration.
	 * @param storageConfig The storage configuration.
	 * @param callback The callback for index modifications.
	 * @throws IOException On any I/O error.
	 */
	public ConcurrentTABPlusTree(TABPlusConfig<Key, Value> config, ConcurrentContainerStorageConfig storageConfig, IndexModificationCallback<Value> callback) throws IOException {
		super(config, storageConfig,callback);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void insert(Value v) throws IOException {
		synchronized (rootLock) {
			super.insert(v);
		}
	}

	@Override
	public void insert(Iterator<Value> values, boolean sorted) throws IOException {
		synchronized (rootLock) {
			super.insert(values, sorted);
		}
	}

	@Override
	public void append(Value value) throws IOException, IllegalArgumentException, IllegalStateException {
		synchronized (rootLock) {
			super.append(value);
		}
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

		if (dataOrdered)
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
					// Create a copy for incoming queries if required
					try {
						snapshots.compute(id, (key, old) -> {
							if (old == null) {
								try (ReadOnly<Long, TABPlusPage<Key, Value>> rop =
											 sc.getBuffer().getReadOnlyInstance(key).orElseThrow()) {
									return rop.getValue()
											.copy(config.getBlockFactory());
								} catch (IOException e) {
									throw new WrappingIOException(e);
								}
							} else {
								return old;
							}
						});
					} catch (WrappingIOException wio) {
						throw wio.getCause();
					}
					return sc.getBuffer().getWritableInstance(id);
				}

				@Override
				public void close() {
					// For all new queries the merged stuff will be visible
					snapshots = new ConcurrentHashMap<>();
				}
			};
		else
			return new AbstractOutOfOrderMerger<>(config, snapshot, callback) {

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
					// Create a copy for incoming queries if required
					try {
						snapshots.compute(id, (key, old) -> {
							if (old == null) {
								try (ReadOnly<Long, TABPlusPage<Key, Value>> rop =
											 sc.getBuffer().getReadOnlyInstance(key).orElseThrow()) {
									return rop.getValue()
											.copy(config.getBlockFactory());
								} catch (IOException e) {
									throw new WrappingIOException(e);
								}
							} else {
								return old;
							}
						});
					} catch (WrappingIOException wio) {
						throw wio.getCause();
					}
					return sc.getBuffer().getWritableInstance(id);
				}

				@Override
				public void close() {
					// For all new queries the merged stuff will be visible
					snapshots = new ConcurrentHashMap<>();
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

			// Refer to correct version of readOnlyCopies
			final ConcurrentHashMap<Long, TABPlusPage<Key, Value>> localSnapshots =
				ConcurrentTABPlusTree.this.snapshots;

			@SuppressWarnings({ "unchecked", "rawtypes" })
			@Override
			protected Optional<ReadOnly<Long, TABPlusPage<Key, Value>>> retrieve(long id) throws IOException {
				Optional[] result = new Optional[1];

				try {
					localSnapshots.compute(id, (key, old) -> {
						// No copy... return page associated with buffer
						if ( old == null ) {
							try {
								result[0] = sc.getBuffer().getReadOnlyInstance(key);
								return null;
							}
							catch (IOException e) {
								throw new WrappingIOException(e);
							}
						}
						// There is a copy. Return it.
						else {
							result[0] = Optional.of(new TransientReadOnly<>(id, old));
							return old;
						}
					});
				}
				catch (WrappingIOException wio) {
					throw wio.getCause();
				}
				return result[0];
			}
		};
	}
}
