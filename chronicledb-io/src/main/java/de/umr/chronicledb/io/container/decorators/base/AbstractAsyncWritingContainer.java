package de.umr.chronicledb.io.container.decorators.base;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.VariableBlockSize;
import de.umr.chronicledb.io.raw.Block;

/**
 * Delegates update calls to a separate thread.
 */
public abstract class AbstractAsyncWritingContainer implements Container, VariableBlockSize {

	private static class InFlight {

		private final Future<Long>	future;
		private final long			id;

		/**
		 * Creates a new InFlight instance
		 * 
		 * @param future The future handle.
		 * @param id the id of the in-flight block.
		 */
		public InFlight(Future<Long> future, long id) {
			this.future = future;
			this.id = id;
		}
		
		public void waitForId(long id) {
			if ( this.id == id ) {
				try {
					future.get();
				}
				catch ( ExecutionException ee ) {
					// Will be handled by awaitCompletion
				}
				catch (InterruptedException ie) {
					throw new IllegalStateException(
							"Interrupted while waiting for previous operation to complete.", ie);
				}
			}
		}
	}

	private final ExecutorService		executor	= Executors.newFixedThreadPool(1);

	private final Container				delegate;

	private volatile InFlight			inFlight;

	/**
	 * Creates a new instance
	 * 
	 * @param container
	 *            The underlying container.
	 */
	protected AbstractAsyncWritingContainer(Container container) {
		this.delegate = container;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<Block> get(long id) throws IllegalStateException, IOException {
		waitForId(id);
		return this.delegate.get(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized void update(long id, Block value) throws IllegalStateException, IOException {
		if ( !delegate.isOpen() )
			throw new IllegalStateException("Operation not permitted on closed container.");

		awaitCompletion();

		this.inFlight = new InFlight(executor.submit(() -> {
			AbstractAsyncWritingContainer.this.delegate.update(id, value);
			return id;
		}),id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized long insert(Block value) throws IllegalStateException, IOException {
		final long id = delegate.reserve();
		awaitCompletion();

		this.inFlight = new InFlight( executor.submit(() -> {
			AbstractAsyncWritingContainer.this.delegate.update(id, value);
			return id;
		}), id);
		return id;
	}

	final void awaitCompletion() throws IOException {
		if ( inFlight == null )
			return;
		try {
			inFlight.future.get();
		}
		catch (InterruptedException e) {
			throw new IllegalStateException(
					"Unable to write block. Interrupted while waiting for previous write to complete.", e);
		}
		catch (ExecutionException e) {
			final Throwable cause = e.getCause();
			if ( cause instanceof IOException )
				throw new IOException("Async write failed.", cause);
			else if ( cause instanceof IllegalArgumentException )
				throw new IllegalArgumentException("Async write failed.", cause);
			else
				throw new IllegalStateException("Async write failed.", cause);
		}
		finally {
			inFlight = null;
		}
	}

	private void waitForId(long id) {
		InFlight check;
		if ( (check = inFlight) != null )
			check.waitForId(id);

	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized void close() throws IOException {
		executor.shutdown();
		try {
			awaitCompletion();
		}
		finally {
			this.delegate.close();
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete() throws IOException, IllegalStateException {
		this.delegate.delete();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isOpen() {
		return this.delegate.isOpen();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public long reserve() throws IllegalStateException, IOException {
		return this.delegate.reserve();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(long id) throws IllegalStateException, IOException {
		waitForId(id);
		return this.delegate.contains(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(long id) throws IllegalStateException, IOException {
		return this.delegate.isUpdateable(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized void remove(long id) throws IllegalStateException, IOException {
		waitForId(id);
		this.delegate.remove(id);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public synchronized Iterator<Long> getIds() throws IOException {
		awaitCompletion();
		return this.delegate.getIds();
	}
}
