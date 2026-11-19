package de.umr.chronicledb.io.util;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.raw.Block;

/**
 * 
 */
public class TestContainer implements ConcurrentContainer, VariableBlockSize {

	private static final Set<String>											OPEN_STORES		=
		ConcurrentHashMap.newKeySet();

	private static final ConcurrentMap<String, ConcurrentHashMap<Long, Block>>	GLOBAL_STORE	=
		new ConcurrentHashMap<>();

	public static void delete(String name) {
		GLOBAL_STORE.remove(name);
	}

	private final AtomicLong						idSequence	= new AtomicLong(-1L);

	private final Set<Long>							reserved	=
		ConcurrentHashMap.newKeySet(2 * Runtime.getRuntime().availableProcessors());

	private final ConcurrentHashMap<Long, Block>	store;

	private final Object							closeLock	= new Object();

	private volatile boolean						closed		= false;

	private final String							name;

	/**
	 * Creates a new TestContainer instance
	 * 
	 * @param name The name of the container
	 */
	public TestContainer(String name) throws IOException {
		this.name = name;
		try {
			this.store = GLOBAL_STORE.compute(name, (k, v) -> {
				if ( !OPEN_STORES.add(name) )
					throw new WrappingIOException(new IOException("Container already open!"));

				return (v == null) ? new ConcurrentHashMap<>() : v;
			});
		}
		catch (WrappingIOException wio) {
			throw wio.getCause();
		}
	}

	/**
	 * @return the name
	 */
	public String getName() {
		return this.name;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close() {
		synchronized (closeLock) {
			if ( closed )
				return;
			OPEN_STORES.remove(name);
			closed = true;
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
	public void delete() throws IllegalStateException {
		synchronized (closeLock) {
			if ( !closed )
				throw new IllegalStateException("Operation not permitted on open container.");
			GLOBAL_STORE.remove(name);
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserve() throws IllegalStateException {
		ensureOpen();
		long result = idSequence.incrementAndGet();
		reserved.add(result);
		return result;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException {
		ensureOpen();
		if ( id < 0 )
			throw new IllegalArgumentException(String.format("Invalid ID: %d.", id));

		return store.compute(id, (k, v) -> v) != null || reserved.contains(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(long id, final Block value) throws IllegalStateException {
		ensureOpen();
		if ( id < 0 )
			throw new IllegalArgumentException(String.format("Invalid ID: %d.", id));

		store.compute(id, (key, old) -> {
			if ( old != null || reserved.remove(key) )
				return value;
			else
				throw new IllegalArgumentException(String.format("Unknown ID: %d.", id));
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void remove(long id) throws IllegalStateException {
		ensureOpen();
		if ( id < 0 )
			throw new IllegalArgumentException(String.format("Invalid ID: %d.", id));

		store.compute(id, (key, val) -> {
			if ( val == null )
				throw new IllegalArgumentException(String.format("Invalid ID: %d.", key));
			else
				return null;
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException {
		ensureOpen();
		if ( id < 0 )
			throw new IllegalArgumentException(String.format("Invalid ID: %d.", id));
		return store.compute(id, (key, val) -> val) != null;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException {
		ensureOpen();
		if ( id < 0 )
			throw new IllegalArgumentException(String.format("Invalid ID: %d.", id));
		return Optional.ofNullable(store.compute(id, (key, val) -> val));
	}

	private void ensureOpen() {
		if ( closed )
			throw new IllegalStateException("Operation not permitted on closed container.");
	}

	public Map<Long, Block> getStore() {
		return store;
	}

//	public Set<Long> getReserved() {
//		return reserved;
//	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds()  {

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
					if ( store.containsKey(nextId) )
						return nextId;
				}
				return null;
			}
		};
	}

}
