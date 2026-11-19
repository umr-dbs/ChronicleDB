package de.umr.chronicledb.io.container.impl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.TestUtil;

@RunWith(Parameterized.class)
public abstract class AbstractContainerTest {

	@Parameters(name = "directIO={0}, DirectByteBuffer={1}, Endianess={2}")
	public static Collection<Object[]> data() {
		return Arrays
				.asList(new Object[][] { { false, false, ByteOrder.BIG_ENDIAN }, { false, true, ByteOrder.BIG_ENDIAN },
						//			{ true, false, ByteOrder.BIG_ENDIAN }, { true, true, ByteOrder.BIG_ENDIAN },
						{ false, false, ByteOrder.LITTLE_ENDIAN }, { false, true, ByteOrder.LITTLE_ENDIAN },
				//			{ true, false, ByteOrder.LITTLE_ENDIAN }, { true, true, ByteOrder.LITTLE_ENDIAN }
				});
	}

	protected final boolean			directIO;

	protected final BlockFactory	blockFactory;

	protected final int				blockSize	= 8192;

	protected final Block			defaultBlock;

	/**
	 * Creates a new BlockFileIOTest instance
	 */
	public AbstractContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		this.directIO = directIO;
		this.blockFactory = new ByteBufferBlockFactory(directByteBuffer, order);
		this.defaultBlock = this.blockFactory.create(blockSize);

		ByteBuffer bytes = this.defaultBlock.getBytes();
		while (bytes.hasRemaining()) {
			bytes.putLong(42);
		}
	}

	abstract protected Container createContainer(boolean directIO, int blockSize, BlockFactory factory)
			throws IOException;

	@Test
	public void testOpen() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			Assert.assertTrue(bfc.isOpen());
		}
	}

	@Test
	public void testReOpen() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.insert(defaultBlock);
			bfc.reserve();
			bfc.remove(0L);
		}

		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			TestUtil.validateReadBlock(defaultBlock, bfc.get(1L).orElseThrow());
			Assert.assertFalse(bfc.contains(0L));
			Assert.assertFalse(bfc.isUpdateable(2L));
		}
	}

	@Test
	public void testReserve() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			for (long i = 0; i < 10; i++) {
				Assert.assertEquals(i, bfc.reserve());
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testReserveClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.reserve();

		}
	}

	@Test(expected = IOException.class)
	public void testDoubleOpen() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			Assert.assertTrue(bfc.isOpen());
			createContainer(directIO, blockSize, blockFactory);
			Assert.fail();
		}
	}

	/////////////////////////////// CLOSE /////////////////////////////

	@Test
	public void testClose() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			Assert.assertTrue(bfc.isOpen());
			bfc.close();
			Assert.assertFalse(bfc.isOpen());
		}
	}

	/////////////////////////////// INSERT ////////////////////////////

	@Test(expected = IllegalStateException.class)
	public void testInsertClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.insert(defaultBlock);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testInsertTooLessBytesRemaining() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(new Block() {

				@Override
				public int getSize() {
					return defaultBlock.getSize();
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(defaultBlock.getSize() - 1);
				}
			});
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testInsertTooManyBytesRemaining() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(new Block() {

				@Override
				public int getSize() {
					return defaultBlock.getSize();
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(defaultBlock.getSize() + 1);
				}
			});
		}
	}

	@Test
	public void testInsertFreshId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id).orElseThrow());
		}
	}

	////////////////////////////// UPDATE /////////////////////////////

	@Test
	public void testUpdateReserved() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, defaultBlock);
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id).orElseThrow());
		}
	}

	@Test
	public void testUpdateExisting() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, defaultBlock);
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id).orElseThrow());

			Block upd = blockFactory.create(defaultBlock.getSize());
			ByteBuffer bytes = upd.getBytes();
			while (bytes.hasRemaining()) {
				bytes.putLong(4711L);
			}
			bfc.update(id, upd);

			TestUtil.validateReadBlock(upd, bfc.get(id).orElseThrow());

		}
	}

	@Test(expected = IllegalStateException.class)
	public void testUpdateClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.update(0L, defaultBlock);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateTooLessBytesRemaining() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, new Block() {

				@Override
				public int getSize() {
					return defaultBlock.getSize();
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(defaultBlock.getSize() - 1);
				}
			});
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateTooManyBytesRemaining() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, new Block() {

				@Override
				public int getSize() {
					return defaultBlock.getSize();
				}

				@Override
				public ByteBuffer getBytes() {
					return ByteBuffer.allocate(defaultBlock.getSize() + 1);
				}
			});
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateNegativeId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.update(-1L, defaultBlock);
		}
	}

	@Test
	public void testUpdateInvalidId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id1 = bfc.reserve();

			try {
				bfc.update(id1 + 1, defaultBlock);
				Assert.fail();
			}
			catch (IllegalArgumentException iae) {
				// Expected
			}
		}
	}

	@Test
	public void testUpdateDeletedId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id1 = bfc.reserve();
			long id2 = bfc.reserve();
			bfc.update(id1, defaultBlock);
			bfc.update(id2, defaultBlock);

			TestUtil.validateReadBlock(defaultBlock, bfc.get(id1).orElseThrow());
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id2).orElseThrow());
			bfc.remove(id1);
			try {
				bfc.update(id1, defaultBlock);
				Assert.fail();
			}
			catch (IllegalArgumentException iae) {
				// Expected
			}
		}
	}

	@Test
	public void testGet() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id).orElseThrow());
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.get(0L);
		}
	}

	@Test
	public void testGetReserved() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			Assert.assertFalse(bfc.get(id).isPresent());
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetNegativeId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.get(-1L);
		}
	}

	@Test
	public void testGetInvalidId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			Assert.assertFalse(bfc.get(id + 1).isPresent());
		}
	}

	@Test
	public void testContains() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			Assert.assertTrue(bfc.contains(id));
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testContainsClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.contains(0L);
		}
	}

	@Test
	public void testContainsReserved() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			Assert.assertFalse(bfc.contains(id));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testContainsNegativeId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.contains(-1L);
		}
	}

	@Test
	public void testContainsInvalidIdAboveSeq() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			Assert.assertFalse(bfc.contains(id + 1));
		}
	}

	@Test
	public void testContainsInvalidIdDeleted() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			long id2 = bfc.insert(defaultBlock);
			Assert.assertTrue(id2 > id);
			bfc.remove(id);
			Assert.assertFalse(bfc.contains(id));
		}
	}

	///////////////////////////////////////// IS_UPDATEABLE ////////////////////////////////////

	@Test
	public void testIsUpdateablePresent() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			Assert.assertTrue(bfc.isUpdateable(id));
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testIsUpdateableClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.close();
			bfc.isUpdateable(0L);
		}
	}

	@Test
	public void testIsUpdateableReserved() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			Assert.assertTrue(bfc.isUpdateable(id));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testIsUpdateableNegativeId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.isUpdateable(-1L);
		}
	}

	@Test
	public void testIsUpdateableInvalidIdAboveSeq() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			Assert.assertFalse(bfc.isUpdateable(id + 1));
		}
	}

	@Test
	public void testIsUpdateableDeleted() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			long id2 = bfc.insert(defaultBlock);
			Assert.assertTrue(id2 > id);
			bfc.remove(id);
			Assert.assertFalse(bfc.isUpdateable(id));
		}
	}

	///////////////////////////////////////// REMOVE ////////////////////////////////////

	@Test
	public void testRemove() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			TestUtil.validateReadBlock(defaultBlock, bfc.get(id).orElseThrow());
			bfc.remove(id);
			Assert.assertFalse(bfc.get(id).isPresent());
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testRemoveClosed() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.close();
			bfc.remove(0L);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testRemoveReserved() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.reserve();
			bfc.remove(id);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testRemoveNegativeId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.insert(defaultBlock);
			bfc.remove(-1L);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testRemoveInvalidId() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);
			bfc.remove(id + 1);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testDeleteOpen() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			bfc.delete();
		}
	}

	////////////////////////////////// IDS ////////////////////////////////

	@Test
	public void testIdsEmpty() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			Assert.assertFalse(bfc.getIds().hasNext());
		}
	}

	@Test
	public void testIdsSimple() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			long id = bfc.insert(defaultBlock);

			Iterator<Long> iter = bfc.getIds();

			Assert.assertTrue(iter.hasNext());
			Assert.assertEquals(id, iter.next().longValue());
			Assert.assertFalse(iter.hasNext());
		}
	}

	@Test
	public void testIdsMultiple() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			List<Long> ids = new ArrayList<>();

			for (int i = 0; i < 10; i++) {
				ids.add(bfc.insert(defaultBlock));
			}

			List<Long> check = new ArrayList<>();
			bfc.getIds().forEachRemaining(check::add);

			Assert.assertEquals(ids, check);
		}
	}

	@Test
	public void testIdsRemoval() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			List<Long> ids = new ArrayList<>();

			for (int i = 0; i < 10; i++) {
				ids.add(bfc.insert(defaultBlock));
			}

			Long toRemove = ids.remove(3);
			bfc.remove(toRemove);

			List<Long> check = new ArrayList<>();
			bfc.getIds().forEachRemaining(check::add);

			Assert.assertEquals(ids, check);
		}
	}

	@Test
	public void testReflectRemoval() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			List<Long> ids = new ArrayList<>();

			for (int i = 0; i < 10; i++) {
				ids.add(bfc.insert(defaultBlock));
			}

			List<Long> check = new ArrayList<>();
			Iterator<Long> iter = bfc.getIds();
			check.add(iter.next());

			Long toRemove = ids.remove(3);
			bfc.remove(toRemove);

			iter.forEachRemaining(check::add);

			Assert.assertEquals(ids, check);
		}
	}

	@Test
	public void testReflectInsertion() throws IOException {
		try (Container bfc = createContainer(directIO, blockSize, blockFactory)) {
			List<Long> ids = new ArrayList<>();

			for (int i = 0; i < 10; i++) {
				ids.add(bfc.insert(defaultBlock));
			}

			List<Long> check = new ArrayList<>();
			Iterator<Long> iter = bfc.getIds();
			check.add(iter.next());

			ids.add(bfc.insert(defaultBlock));

			iter.forEachRemaining(check::add);

			Assert.assertEquals(ids, check);
		}
	}

}
