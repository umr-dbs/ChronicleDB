package de.umr.chronicledb.io.container.decorators.base;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.container.impl.AbstractContainerTest;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.TestContainer;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
public abstract class AbstractLZ4CompressionContainerTest extends AbstractContainerTest {

	private final String CONTAINER_NAME = getClass().getName();

	/**
	 * Creates a new LZ4CompressionContainerTest instance
	 * 
	 * @param directIO Flag to indicate whether to use direct I/O.
	 * @param directByteBuffer Flag to indicate whether to use direct byte buffers.
	 * @param order The byte order to use.
	 */
	public AbstractLZ4CompressionContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	private final BlockFactory	factory		= new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN);

	protected abstract AbstractLZ4CompressionContainer createContainer(TestContainer underlying, int blockSize, BlockFactory factory);

	@Before
	@After
	public void tearDown() {
		TestContainer.delete(CONTAINER_NAME);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Container createContainer(boolean directIO, int blockSize, BlockFactory factory) throws IOException {
		return createContainer(new TestContainer(CONTAINER_NAME), blockSize, factory);
	}

	@Test
	public void testGetNotPresent() throws IOException {
		try (Container con = createContainer(new TestContainer(CONTAINER_NAME), blockSize, factory)) {
			Assert.assertFalse(con.get(0L).isPresent());
		}
	}

	@Test
	public void testUpdate() throws IOException {
		TestContainer tc = new TestContainer(CONTAINER_NAME);

		long id;
		try (Container con = createContainer(tc, blockSize, factory)) {

			id = con.reserve();
			Block b = TestUtil.createBlock(factory, id, blockSize);

			con.update(id, b);

			var read = con.get(id);

			TestUtil.validateReadBlock(b, read.orElseThrow());
			Assert.assertNotSame(b, read.orElseThrow());
		}

		Block stored = tc.getStore().get(id);
		Assert.assertTrue(stored.getBytes().remaining() < blockSize);
	}

	@Test
	public void testInsert() throws IOException {
		TestContainer tc = new TestContainer(CONTAINER_NAME);

		long id;
		try (Container con = createContainer(tc, blockSize, factory)) {

			Block b = TestUtil.createBlock(factory, 1337L, blockSize);

			id = con.insert(b);

			var read = con.get(id);

			TestUtil.validateReadBlock(b, read.orElseThrow());
			Assert.assertNotSame(b, read.orElseThrow());
		}

		Block stored = tc.getStore().get(id);
		Assert.assertTrue(stored.getBytes().remaining() < blockSize);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateBlockSizeTooSmall() throws IOException {
		try (Container con = createContainer(directIO, blockSize, factory)) {
			long id = con.reserve();
			con.update(id, TestUtil.createBlock(factory, id, blockSize - 1));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateBlockSizeTooLarge() throws IOException {
		try (Container con = createContainer(directIO, blockSize, factory)) {
			long id = con.reserve();
			con.update(id, TestUtil.createBlock(factory, id, blockSize + 1));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateTooLessBytesRemaining() throws IOException {
		try (Container con = createContainer(directIO, blockSize, factory)) {
			long id = con.reserve();
			con.update(id, new Block() {

				@Override
				public int getSize() {
					return blockSize;
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(blockSize - 1);
				}
			});
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateTooManyBytesRemaining() throws IOException {
		try (Container con = createContainer(directIO, blockSize, factory)) {
			long id = con.reserve();
			con.update(id, new Block() {

				@Override
				public int getSize() {
					return blockSize;
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(blockSize + 1);
				}
			});
		}
	}

}
