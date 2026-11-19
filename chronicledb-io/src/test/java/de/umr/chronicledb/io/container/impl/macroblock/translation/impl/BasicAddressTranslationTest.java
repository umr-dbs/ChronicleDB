package de.umr.chronicledb.io.container.impl.macroblock.translation.impl;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.io.container.impl.macroblock.translation.AddressTranslationLayer;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
public abstract class BasicAddressTranslationTest {

	protected final Path			file		=
		TestUtil.TEST_ROOT_DIR.resolve("mbc").resolve("addressTranslation").resolve("data.bin");

	protected final BlockFactory	bf			=
		new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN);

	protected RawBlockIO			io;

	private final int				blockSize	= 512;

	@Before
	public void setUp() throws IOException {
		Files.createDirectories(file.getParent());
		Files.deleteIfExists(file);
		io = new FileChannelBlockIO(file, blockSize, false);
	}

	@After
	public void tearDown() throws IOException {
		io.close();
		io.delete();
	}

	protected abstract AddressTranslationLayer getTranslation() throws IOException;

	@Test
	public void testLoadEmpty() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		Assert.assertFalse(tat.getTranslation(0L).isPresent());
		Assert.assertFalse(tat.contains(0L));
		Assert.assertFalse(tat.isUpdateable(0L));
		tat.close(io);

		tat = getTranslation();
		Assert.assertFalse(tat.getTranslation(0L).isPresent());
		Assert.assertFalse(tat.contains(0L));
		Assert.assertFalse(tat.isUpdateable(0L));
		tat.close(io);
	}

	@Test
	public void testReserve() throws IOException {
		AddressTranslationLayer tat = getTranslation();

		long id = tat.reserveEntryId();
		Assert.assertTrue(tat.isUpdateable(id));
		Assert.assertFalse(tat.contains(id));

		tat.close(io);

		tat = getTranslation();

		Assert.assertFalse(tat.isUpdateable(id));
		Assert.assertFalse(tat.contains(id));

		Assert.assertEquals(id, tat.reserveEntryId());
		tat.close(io);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateInvalidId() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		tat.updateTranslation(-1L, 0L);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateInvalidMacroBlockId() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		tat.updateTranslation(tat.reserveEntryId(), -1L);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateDeletedEntry() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		long id = tat.reserveEntryId();
		tat.updateTranslation(id, 42);
		Assert.assertEquals(42, tat.removeTranslation(id));

		tat.updateTranslation(id, 43);
	}

	@Test
	public void testUpdateOldMapping() throws IOException {

		final int mappings = TranslationBlock.getMappingsPerBlock(blockSize) + 1;

		AddressTranslationLayer tat = getTranslation();

		for (int i = 0; i < mappings; i++) {
			tat.updateTranslation(tat.reserveEntryId(), i + 42);
		}

		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}

		tat.updateTranslation(42, 42);
		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			if ( i != 42 )
				Assert.assertEquals(i + 42, get.getAsLong());
			else
				Assert.assertEquals(42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testRemoveEntry() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		long id = tat.reserveEntryId();
		tat.updateTranslation(id, 42);
		Assert.assertEquals(42, tat.removeTranslation(id));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testDoubleRemoveEntry() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		long id = tat.reserveEntryId();
		tat.updateTranslation(id, 42);
		Assert.assertEquals(42, tat.removeTranslation(id));
		tat.removeTranslation(id);
		tat.close(io);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testRemoveReservedEntry() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		long id = tat.reserveEntryId();
		tat.removeTranslation(id);
		tat.close(io);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetInvalidId() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		tat.getTranslation(-1L);
	}

	@Test
	public void testGetNotPresent() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		long id = tat.reserveEntryId();
		tat.updateTranslation(id, 43);
		tat.removeTranslation(id);
		Assert.assertFalse(tat.getTranslation(id).isPresent());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testContainsInvalidId() throws IOException {
		AddressTranslationLayer tat = getTranslation();
		tat.contains(-1L);
	}

}
