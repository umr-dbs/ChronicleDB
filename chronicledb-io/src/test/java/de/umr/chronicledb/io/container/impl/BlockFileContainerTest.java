package de.umr.chronicledb.io.container.impl;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.io.container.impl.block.AbstractBlockFileContainer;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.chronicledb.io.util.TestUtil;

public class BlockFileContainerTest extends AbstractContainerTest {

	protected final Path	dir			= TestUtil.TEST_ROOT_DIR.resolve("bfc");

	protected final String	name		= "container";

	/**
	 * Creates a new BlockFileIOTest instance
	 */
	public BlockFileContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order) {
		super(directIO, directByteBuffer, order);
	}

	@Before
	@After
	public void tearDown() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected AbstractBlockFileContainer createContainer(boolean directIO, int blockSize, BlockFactory factory) throws IOException {
		return new BlockFileContainer(dir, name, blockSize, directIO, factory);
	}

	@Test(expected = IOException.class)
	public void testOpenCorruptedDataFile() throws IOException {
		Path dataFile;
		try (var bfc = createContainer(directIO, blockSize, blockFactory)) {
			dataFile = bfc.getDataFilePath();
		}
		try (RandomAccessFile raf = new RandomAccessFile(dataFile.toFile(), "rw")) {
			raf.setLength(blockSize - 1);
		}
		createContainer(directIO, blockSize, blockFactory);
	}

	@Test
	public void testReserveRegain() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (long i = 0; i < 2; i++) {
				Assert.assertEquals(i, bfc.insert(defaultBlock));
			}
			bfc.remove(0L);

			Assert.assertEquals(0L, bfc.reserve());

		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testInsertBlockSizeTooSmall() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			bfc.insert(blockFactory.create(blockSize - 1));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testInsertBlockSizeTooLarge() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			bfc.insert(blockFactory.create(blockSize + 1));
		}
	}

	@Test
	public void testInsertRegainId() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id1 = bfc.insert(defaultBlock);
			long id2 = bfc.insert(defaultBlock);
			Assert.assertTrue(id1 < id2);
			bfc.remove(id1);
			Assert.assertEquals(id1, bfc.insert(defaultBlock));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateBlockSizeTooSmall() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, blockFactory.create(blockSize - 1));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateBlockSizeTooLarge() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			bfc.update(id, blockFactory.create(blockSize + 1));
		}
	}

	@Test
	public void testDelete() throws IOException {
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			bfc.close();
			bfc.delete();
			for (Path path : bfc.getAssociatedFiles()) {
				Assert.assertFalse(Files.exists(path));
			}
		}
	}

	@Test
	public void testReOpenLargeFreespace() throws IOException {
		int numBlocks = blockSize / Long.BYTES + 10;
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks; i++)
				bfc.insert(defaultBlock);

			for (int i = 0; i < numBlocks - 1; i++)
				bfc.remove(i);
		}

		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks - 1; i++)
				Assert.assertFalse(bfc.contains(i));

			Assert.assertTrue(bfc.contains(numBlocks - 1));

			for (long id = 0; id < numBlocks - 1; id++)
				Assert.assertEquals(id, bfc.reserve());
		}
	}

	@Test
	public void testReOpenLargeFreespaceDirtyShutdown() throws IOException {
		int numBlocks = blockSize / Long.BYTES + 10;
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks; i++)
				bfc.insert(defaultBlock);

			for (int i = 0; i < numBlocks - 1; i++)
				bfc.remove(i);

			bfc.close();
			Files.deleteIfExists(
				bfc.getAssociatedFiles().stream().filter(x -> x.toString().endsWith(".fcs")).findFirst().orElseThrow());
		}

		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks - 1; i++)
				Assert.assertFalse(bfc.contains(i));

			Assert.assertTrue(bfc.contains(numBlocks - 1));

			for (long id = 0; id < numBlocks - 1; id++)
				Assert.assertEquals(id, bfc.reserve());
		}
	}

	@Test
	public void testReOpenLargeFreespaceCorruptedShutdownFile() throws IOException {
		int numBlocks = blockSize / Long.BYTES + 10;
		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks; i++)
				bfc.insert(defaultBlock);

			for (int i = 0; i < numBlocks - 1; i++)
				bfc.remove(i);

			bfc.close();
			try (RandomAccessFile raf = new RandomAccessFile(
				bfc.getAssociatedFiles().stream().filter(x -> x.toString().endsWith(".fcs")).findFirst().orElseThrow().toFile(),
				"rw")) {
				raf.writeByte(17);
			}
		}

		try (var bfc = createContainer(directIO, blockSize,blockFactory)) {
			for (int i = 0; i < numBlocks - 1; i++)
				Assert.assertFalse(bfc.contains(i));

			Assert.assertTrue(bfc.contains(numBlocks - 1));

			for (long id = 0; id < numBlocks - 1; id++)
				Assert.assertEquals(id, bfc.reserve());
		}
	}
}
