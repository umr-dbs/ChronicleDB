package de.umr.chronicledb.io.container.decorators.base;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.concurrent.container.impl.ConcurrentLockingBlockFileContainer;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.impl.AbstractContainerTest;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
public abstract class AbstractAsyncWritingContainerTest extends AbstractContainerTest {

	private final String CONTAINER_NAME = getClass().getName();
	
	private final Path dir = TestUtil.TEST_ROOT_DIR.resolve("asyncWritingContainer");
	
	@Before
	@After
	public void tearDown() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	/**
	 * Creates a new LZ4CompressionContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public AbstractAsyncWritingContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	protected abstract AbstractAsyncWritingContainer createContainer(ConcurrentContainer underlying);

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected final Container createContainer(boolean directIO, int blockSize, BlockFactory factory) throws IOException {
		return new AwaitingAsyncContainer(createContainer(new ConcurrentLockingBlockFileContainer(dir, CONTAINER_NAME, blockSize, directIO, factory)));
	}
	
	@Test
	public void testGetInFlight() throws IOException, InterruptedException, ExecutionException, TimeoutException {
		testWaitForInflight( (c,id) -> {
			try {
				return c.get(id);
			}
			catch (IOException ex) {
				throw new WrappingIOException(ex);
			}
		} );
	}
	
	@Test
	public void testContainsInFlight() throws IOException, InterruptedException, ExecutionException, TimeoutException {
		testWaitForInflight( (c,id) -> {
			try {
				return c.contains(id);
			}
			catch (IOException ex) {
				throw new WrappingIOException(ex);
			}
		} );
	}
	
	@Test
	public void testRemoveInFlight() throws IOException, InterruptedException, ExecutionException, TimeoutException {
		testWaitForInflight( (c,id) -> {
			try {
				c.remove(id);
				Assert.assertFalse(c.contains(id));
				
				return true;
			}
			catch (IOException ex) {
				throw new WrappingIOException(ex);
			}
		} );
	}
	
	private <T> void testWaitForInflight(BiFunction<Container, Long, T> fetcher) throws IOException, InterruptedException, ExecutionException, TimeoutException {
		final SleepingContainer sleeper = new SleepingContainer(new ConcurrentLockingBlockFileContainer(
				dir, 
				CONTAINER_NAME, 
				blockSize, 
				directIO, 
				blockFactory));
		
		ExecutorService es = Executors.newFixedThreadPool(1);
		
		try (  var con = createContainer(sleeper) ) {
			long id1 = con.insert(defaultBlock);
			sleeper.resume();
			
			long id2 = con.insert(defaultBlock);
			
			// Call with first id (bypass sleep)
			Assert.assertNotNull(fetcher.apply(con, id1));
			
			// Run into lock
			var f = es.submit( () -> fetcher.apply(con, id2) );
			sleeper.resume();
			Assert.assertNotNull(f.get(2, TimeUnit.SECONDS));
		}
		
	}
	
	
	private static class SleepingContainer implements ConcurrentContainer {
		private final Container delegate;
		
		private final Object sleep = new Object();
		
		private final AtomicBoolean sleeping = new AtomicBoolean();

		public SleepingContainer(ConcurrentContainer delegate) {
			this.delegate = delegate;
		}
		
		public void resume() {
			while ( !sleeping.getAcquire() );
			synchronized (sleep) {
				sleeping.setRelease(false);
				sleep.notify();
			}
		}

		@Override
		public Optional<Block> get(long id) throws IllegalStateException, IOException {
			return this.delegate.get(id);
		}

		@Override
		public void update(long id, Block value) throws IllegalStateException, IOException {
			synchronized (sleep) {
				try {
					sleeping.setRelease(true);
					sleep.wait();
				}
				catch (InterruptedException ex) {
					throw new IllegalStateException("Error while sleeping.", ex);
				}
			}
			this.delegate.update(id, value);
		}

		@Override
		public long insert(Block value) throws IllegalStateException, IOException {
			synchronized (sleep) {
				try {
					sleeping.setRelease(true);
					sleep.wait();
				}
				catch (InterruptedException ex) {
					throw new IllegalStateException("Error while sleeping.", ex);
				}
			}
			return this.delegate.insert(value);
		}

		@Override
		public void close() throws IOException {
			this.delegate.close();
		}

		@Override
		public void delete() throws IOException, IllegalStateException {
			this.delegate.delete();
		}

		@Override
		public boolean isOpen() {
			return this.delegate.isOpen();
		}

		@Override
		public long reserve() throws IllegalStateException, IOException {
			return this.delegate.reserve();
		}

		@Override
		public boolean contains(long id) throws IllegalStateException, IOException {
			return this.delegate.contains(id);
		}

		@Override
		public boolean isUpdateable(long id) throws IllegalStateException, IOException {
			return this.delegate.isUpdateable(id);
		}

		@Override
		public void remove(long id) throws IllegalStateException, IOException {
			this.delegate.remove(id);
		}

		@Override
		public Iterator<Long> getIds() throws IOException {
			return this.delegate.getIds();
		}		
		
		
		
	}
	
	
	
	static class AwaitingAsyncContainer implements Container {
		private final AbstractAsyncWritingContainer delegate;

		public AwaitingAsyncContainer(AbstractAsyncWritingContainer delegate) {
			this.delegate = delegate;
		}

		@Override
		public Optional<Block> get(long id) throws IllegalStateException, IOException {
			return this.delegate.get(id);
		}

		@Override
		public void update(long id, Block value) throws IllegalStateException, IOException {
			this.delegate.update(id, value);
			this.delegate.awaitCompletion();
		}

		@Override
		public long insert(Block value) throws IllegalStateException, IOException {
			long result =  this.delegate.insert(value);
			this.delegate.awaitCompletion();
			return result;
		}

		@Override
		public void close() throws IOException {
			this.delegate.close();
		}

		@Override
		public void delete() throws IOException, IllegalStateException {
			this.delegate.delete();
		}

		@Override
		public boolean isOpen() {
			return this.delegate.isOpen();
		}

		@Override
		public long reserve() throws IllegalStateException, IOException {
			return this.delegate.reserve();
		}

		@Override
		public boolean contains(long id) throws IllegalStateException, IOException {
			return this.delegate.contains(id);
		}

		@Override
		public boolean isUpdateable(long id) throws IllegalStateException, IOException {
			return this.delegate.isUpdateable(id);
		}

		@Override
		public void remove(long id) throws IllegalStateException, IOException {
			this.delegate.remove(id);
		}

		@Override
		public Iterator<Long> getIds() throws IOException {
			return this.delegate.getIds();
		}
	}
}
