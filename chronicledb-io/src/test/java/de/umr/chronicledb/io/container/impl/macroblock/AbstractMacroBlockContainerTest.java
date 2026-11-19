package de.umr.chronicledb.io.container.impl.macroblock;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.io.container.impl.AbstractContainerTest;
import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer.AddressTranslationType;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
@RunWith(Parameterized.class)
public abstract class AbstractMacroBlockContainerTest extends AbstractContainerTest {

	@Parameters(name = "addressTranslation={4}, copyOnGet={3}, directIO={0}, DirectByteBuffer={1}, Endianess={2}")
	public static Collection<Object[]> data() {
		return Arrays
			.asList(new Object[][] {
				{ false, false, ByteOrder.BIG_ENDIAN, false, AddressTranslationType.PERSISTENT },
				{ false, true, ByteOrder.BIG_ENDIAN, false, AddressTranslationType.PERSISTENT },
				{ false, false, ByteOrder.BIG_ENDIAN, true, AddressTranslationType.PERSISTENT },
				{ false, true, ByteOrder.BIG_ENDIAN, true, AddressTranslationType.PERSISTENT },
				{ false, false, ByteOrder.LITTLE_ENDIAN, false, AddressTranslationType.PERSISTENT },
				{ false, true, ByteOrder.LITTLE_ENDIAN, false, AddressTranslationType.PERSISTENT },
				{ false, false, ByteOrder.LITTLE_ENDIAN, true, AddressTranslationType.PERSISTENT },
				{ false, true, ByteOrder.LITTLE_ENDIAN, true, AddressTranslationType.PERSISTENT },

				{ false, false, ByteOrder.BIG_ENDIAN, false, AddressTranslationType.MAIN_MEMORY },
				{ false, true, ByteOrder.BIG_ENDIAN, false, AddressTranslationType.MAIN_MEMORY },
				{ false, false, ByteOrder.BIG_ENDIAN, true, AddressTranslationType.MAIN_MEMORY },
				{ false, true, ByteOrder.BIG_ENDIAN, true, AddressTranslationType.MAIN_MEMORY },
				{ false, false, ByteOrder.LITTLE_ENDIAN, false, AddressTranslationType.MAIN_MEMORY },
				{ false, true, ByteOrder.LITTLE_ENDIAN, false, AddressTranslationType.MAIN_MEMORY },
				{ false, false, ByteOrder.LITTLE_ENDIAN, true, AddressTranslationType.MAIN_MEMORY },
				{ false, true, ByteOrder.LITTLE_ENDIAN, true, AddressTranslationType.MAIN_MEMORY }
			});
	}

	protected final Path					dir						= TestUtil.TEST_ROOT_DIR.resolve("mbc");

	protected final String					name					= "container";

	protected final int						mbBufferSize			= 400;

	protected final int						translationBufferSize	= 400;

	protected final int						macroBlockSize			= 8192 * 4;

	protected final float					spare					= 0.1f;

	protected final boolean					copyOnGet;

	private final AddressTranslationType	att;

	/**
	 * Creates a new BlockFileIOTest instance
	 */
	protected AbstractMacroBlockContainerTest(boolean directIO, boolean directByteBuffer, ByteOrder order,
		boolean copyOnGet, AddressTranslationType att) {
		super(directIO, directByteBuffer, order);
		this.copyOnGet = copyOnGet;
		this.att = att;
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
	protected final AbstractMacroBlockContainer createContainer(boolean directIO, int blockSize, BlockFactory factory)
		throws IOException {
		return createContainer(directIO, factory, spare, att);
	}

	protected abstract AbstractMacroBlockContainer createContainer(boolean directIO, BlockFactory factory, float spare,
		AddressTranslationType att)
		throws IOException;

	@Test(expected = IOException.class)
	public void testOpenCorruptedDataFile() throws IOException {
		Path dataFile;
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize, blockFactory)) {
			dataFile = bfc.getDataFilePath();
		}
		try (RandomAccessFile raf = new RandomAccessFile(dataFile.toFile(), "rw")) {
			raf.setLength(raf.length() - 1);
		}
		createContainer(directIO, blockSize,blockFactory);
	}

	@Test
	public void testDelete() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			bfc.close();
			bfc.delete();
			for (Path path : bfc.getAssociatedFiles()) {
				Assert.assertFalse(Files.exists(path));
			}
		}
	}

	////////////////// Multi MacroBlock Stuff ////////////////////////7

	@Test
	public void testGet2MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			Block b = TestUtil.createBlock(blockFactory, id, macroBlockSize);
			bfc.update(id, b);

			var b2 = bfc.get(id).orElseThrow();

			TestUtil.validateReadBlock(b, b2);
			Assert.assertNotSame(b, b2);
		}
	}

	@Test
	public void testGet3MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			Block b = TestUtil.createBlock(blockFactory, id, 2 * macroBlockSize);
			bfc.update(id, b);

			var b2 = bfc.get(id).orElseThrow();

			TestUtil.validateReadBlock(b, b2);
			Assert.assertNotSame(b, b2);
		}
	}

	@Test
	public void testOverflowNoPartialEntryInCurrentMacroBlock() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO,blockFactory, 0, att)) {
			final int MACRO_BLOCK_HEADER_SIZE = 25;
			final int ENTRY_HEADER_SIZE = 12;

			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, macroBlockSize - MACRO_BLOCK_HEADER_SIZE - ENTRY_HEADER_SIZE);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, 8192);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);
		}
	}

	@Test
	public void testMultiBlockUpdateToOverflow() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {

			long id = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			Block b2 = TestUtil.createBlock(blockFactory, id, macroBlockSize);
			bfc.update(id, b2);

			get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);
		}
	}

	@Test
	public void testRemove2MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {

			long id = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, macroBlockSize);
			bfc.update(id, b);

			var get = bfc.get(id);
			TestUtil.validateReadBlock(b, get.orElseThrow());
			Assert.assertNotSame(b, get.orElseThrow());

			bfc.remove(id);

			get = bfc.get(id);
			Assert.assertFalse(get.isPresent());

			Assert.assertNotEquals(id, bfc.reserve());
		}
	}

	@Test
	public void testRemove3MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {

			long id = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 2 * macroBlockSize);
			bfc.update(id, b);

			var get = bfc.get(id);
			TestUtil.validateReadBlock(b, get.orElseThrow());
			Assert.assertNotSame(b, get.orElseThrow());

			bfc.remove(id);

			get = bfc.get(id);
			Assert.assertFalse(get.isPresent());

			Assert.assertNotEquals(id, bfc.reserve());
		}
	}

	@Test
	public void testPartialUpdateFits2MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, macroBlockSize);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, macroBlockSize + 8192);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);

		}
	}

	@Test
	public void testPartialUpdateFits3MacroBlocks() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, 2 * macroBlockSize);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, 2 * macroBlockSize + 8192);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);

		}
	}

	@Test
	public void testPartialUpdateGrow2to3() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, macroBlockSize);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, macroBlockSize * 2);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);

		}
	}

	@Test
	public void testPartialUpdateShrink2to1() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, macroBlockSize);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, 8192);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);
		}
	}

	@Test
	public void testPartialUpdateShrink3to2() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, macroBlockSize * 2);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, macroBlockSize);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);

		}
	}

	@Test
	public void testPartialUpdateShrink3to1() throws IOException {
		try (AbstractMacroBlockContainer bfc = createContainer(directIO, blockSize,blockFactory)) {
			long id = bfc.reserve();
			long id2 = bfc.reserve();

			Block b = TestUtil.createBlock(blockFactory, id, 8192);
			bfc.update(id, b);

			Block b2 = TestUtil.createBlock(blockFactory, id2, macroBlockSize * 2);
			bfc.update(id2, b2);

			var get = bfc.get(id).orElseThrow();
			TestUtil.validateReadBlock(b, get);
			Assert.assertNotSame(b, get);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2, get);
			Assert.assertNotSame(b2, get);

			Block b2u = TestUtil.createBlock(blockFactory, id2, 8192);
			bfc.update(id2, b2u);

			get = bfc.get(id2).orElseThrow();
			TestUtil.validateReadBlock(b2u, get);
			Assert.assertNotSame(b2u, get);

		}
	}

}
