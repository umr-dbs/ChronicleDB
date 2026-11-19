package de.umr.chronicledb.io.container.impl.macroblock;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
public class WriteSequentializerTest {

	private final Path			filePath		=
		TestUtil.TEST_ROOT_DIR.resolve("mbc").resolve("writeSequentializer").resolve("data.bin");

	private final int			blockSize		= 512;

	private final BlockFactory	blockFactory	= new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN);

	private RawBlockIO			io;

	@Before
	public void setUp() throws Exception {
		Files.createDirectories(filePath.getParent());
		Files.deleteIfExists(filePath);
		io = new FileChannelBlockIO(filePath, blockSize, false);
	}

	@After
	public void tearDown() throws Exception {
		io.close();
		io.delete();
	}

	@Test(expected = AssertionError.class)
	public void testMacroBlockContainsIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getMacroBlockBackend().contains(-1L);
		}
	}

	@Test
	public void testMacroBlockContainsNotPresent() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertFalse(seq.getMacroBlockBackend().contains(0L));
		}
	}

	@Test
	public void testMacroBlockContainsKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0);
			seq.getMacroBlockBackend().update(0L, mb);
			Assert.assertTrue(seq.getMacroBlockBackend().contains(0L));

		}
	}

	@Test(expected = AssertionError.class)
	public void testMacroBlockFetchIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getMacroBlockBackend().fetch(-1L);
		}
	}

	@Test
	public void testMacroBlockFetchNotPresent() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertFalse(seq.getMacroBlockBackend().fetch(0L).isPresent());
		}
	}

	@Test
	public void testMacroBlockFetch() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0);
			seq.getMacroBlockBackend().update(0L, mb);
			Assert.assertTrue(seq.getMacroBlockBackend().fetch(0L).isPresent());

		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testMacroBlockFetchConversionError() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock mb = TranslationBlock.create(blockFactory, blockSize, 0, 0);
			io.writeBlock(0, mb);
			seq.getMacroBlockBackend().fetch(0L);
		}
	}

	@Test(expected = AssertionError.class)
	public void testMacroBlockIsUpdateableIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getMacroBlockBackend().isUpdateable(-1L);
		}
	}

	@Test
	public void testMacroBlockIsUpdateable() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertTrue(seq.getMacroBlockBackend().isUpdateable(0L));
		}
	}

	@Test
	public void testMacroBlockUpdateImmediateWrite() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0);

			seq.getMacroBlockBackend().update(0L, mb);

			Assert.assertEquals(1, io.getNumberOfBlocks());

			seq.getMacroBlockBackend().update(3L, mb);

			Assert.assertEquals(4, io.getNumberOfBlocks());

		}
	}

	@Test(expected = AssertionError.class)
	public void testMacroBlockUpdateIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0);
			seq.getMacroBlockBackend().update(-1L, mb);
		}
	}

	@Test(expected = UnsupportedOperationException.class)
	public void testMacroBlockDelete() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getMacroBlockBackend().delete(0L);
		}
	}

	////////////////////////////////// TRANSLATION BLOCKS ///////////////////////////////////////////

	@Test(expected = AssertionError.class)
	public void testTranslationBlockContainsIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getTranslationBlockBackend().contains(-1L);
		}
	}

	@Test
	public void testTranslationBlockContainsNotPresent() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertFalse(seq.getTranslationBlockBackend().contains(0L));
		}
	}

	@Test
	public void testTranslationBlockContainsKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock mb = TranslationBlock.create(blockFactory, blockSize, 0, 0);
			seq.getTranslationBlockBackend().update(0L, mb);
			Assert.assertTrue(seq.getTranslationBlockBackend().contains(0L));

		}
	}

	@Test(expected = AssertionError.class)
	public void testTranslationBlockFetchIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getTranslationBlockBackend().fetch(-1L);
		}
	}

	@Test
	public void testTranslationBlockFetchNotPresent() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertFalse(seq.getTranslationBlockBackend().fetch(0L).isPresent());
		}
	}

	@Test
	public void testTranslationBlockFetch() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock mb = TranslationBlock.create(blockFactory, blockSize, 0, 0);
			seq.getTranslationBlockBackend().update(0L, mb);
			Assert.assertTrue(seq.getTranslationBlockBackend().fetch(0L).isPresent());

		}
	}

	@Test
	public void testTranslationBlockFetchPendingWrite() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock mb = TranslationBlock.create(blockFactory, blockSize, 0, 0);
			seq.getTranslationBlockBackend().update(2L, mb);

			Assert.assertEquals(0, io.getNumberOfBlocks());
			Assert.assertTrue(seq.getTranslationBlockBackend().fetch(2L).isPresent());
			Assert.assertEquals(0, io.getNumberOfBlocks());

		}
		Assert.assertEquals(3, io.getNumberOfBlocks());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testTranslationBlockFetchConversionError() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0L);
			io.writeBlock(0, mb);
			seq.getTranslationBlockBackend().fetch(0L);
		}
	}

	@Test(expected = AssertionError.class)
	public void testTranslationBlockIsUpdateableIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getTranslationBlockBackend().isUpdateable(-1L);
		}
	}

	@Test
	public void testTranslationBlockIsUpdateable() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			Assert.assertTrue(seq.getTranslationBlockBackend().isUpdateable(0L));
		}
	}

	@Test
	public void testTranslationBlockUpdateDeferredWrite() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock tb = TranslationBlock.create(blockFactory, blockSize, 0, 0);

			seq.getTranslationBlockBackend().update(0L, tb);

			Assert.assertEquals(1, io.getNumberOfBlocks());

			seq.getTranslationBlockBackend().update(3L, tb);

			Assert.assertEquals(1, io.getNumberOfBlocks());

			// Force out
			MacroBlock mb = MacroBlock.create(blockFactory, blockSize, 0);

			seq.getMacroBlockBackend().update(1L, mb);

			Assert.assertEquals(2, io.getNumberOfBlocks());

			seq.getMacroBlockBackend().update(2L, mb);

			Assert.assertEquals(3, io.getNumberOfBlocks());

			seq.getMacroBlockBackend().update(4L, mb);

			Assert.assertEquals(5, io.getNumberOfBlocks());

			Block b = blockFactory.create(blockSize);
			io.readBlock(3L, b);
			TranslationBlock.load(blockSize, b);
		}
	}

	@Test(expected = AssertionError.class)
	public void testTranslationBlockUpdateIllegalKey() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			TranslationBlock mb = TranslationBlock.create(blockFactory, blockSize, 0, 0);
			seq.getTranslationBlockBackend().update(-1L, mb);
		}
	}

	@Test(expected = UnsupportedOperationException.class)
	public void testTranslationBlockDelete() throws IOException {
		try (WriteSequentializer seq = new WriteSequentializer(io, blockFactory)) {
			seq.getTranslationBlockBackend().delete(0L);
		}
	}

}
