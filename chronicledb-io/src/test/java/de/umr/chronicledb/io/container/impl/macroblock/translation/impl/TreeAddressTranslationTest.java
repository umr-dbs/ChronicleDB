package de.umr.chronicledb.io.container.impl.macroblock.translation.impl;

import java.io.IOException;
import java.nio.file.Files;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree.TranslationBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.util.BufferTestEviction;
import de.umr.chronicledb.io.util.RawIOBufferTestBackend;
import de.umr.chronicledb.io.util.TestUtil;

/**
 * 
 */
public class TreeAddressTranslationTest extends BasicAddressTranslationTest {

	private RawIOBufferTestBackend<TranslationBlock>	backend;

	@Before
	public void setUp() throws IOException {
		super.setUp();
		backend = new RawIOBufferTestBackend<>(bf, io, x -> TranslationBlock.load(io.getBlockSize(), x));
	}

	@Override
	protected TreeAddressTranslation getTranslation() throws IOException {
		int bufferSize = 100;
		Buffer<Long, TranslationBlock> buffer = new MapBuffer<>(bufferSize, backend, new BufferTestEviction());
		return TreeAddressTranslation.load(io, bf, buffer, backend::reserve);
	}

	@Test
	public void testLoadSingleLevel() throws IOException {
		final int mappings = 10;

		TreeAddressTranslation tat = getTranslation();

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

		tat.close(io);

		Assert.assertEquals(io.getBlockSize(), Files.size(file));

		tat = getTranslation();
		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testLoadTwoLevels() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 1;

		TreeAddressTranslation tat = getTranslation();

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

		tat.close(io);

		Assert.assertEquals(3 * io.getBlockSize(), Files.size(file));

		tat = getTranslation();
		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testLoadThreeLevels() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 1;

		TreeAddressTranslation tat = getTranslation();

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
		tat.close(io);

		Assert.assertEquals((TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 4) * io.getBlockSize(),
			Files.size(file));

		tat = getTranslation();
		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testLoadFourLevels() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 1;

		TreeAddressTranslation tat = getTranslation();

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
		tat.close(io);

		Assert.assertEquals(
			(TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
				TranslationBlock.getMappingsPerBlock(io.getBlockSize()) +
				TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 5) * io.getBlockSize(),
			Files.size(file));

		tat = getTranslation();
		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testRecover2Levels() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 + 1;

		TreeAddressTranslation tat = getTranslation();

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

		tat.close(io);

		Assert.assertEquals(4 * io.getBlockSize(), Files.size(file));

		io.truncate(io.getNumberOfBlocks() - 1);

		Assert.assertEquals(3 * io.getBlockSize(), Files.size(file));

		// We expect the first block to be recovered, since we test without macro-blocks
		// That provide the missing mappings.
		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);

		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);

	}

	@Test
	public void testRecoverThreeLevels() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 +
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 1;

		TreeAddressTranslation tat = getTranslation();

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
		tat.close(io);

		Assert.assertEquals((TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 + 6) * io.getBlockSize(),
			Files.size(file));
		io.truncate(io.getNumberOfBlocks() - 1);
		Assert.assertEquals((TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 + 5) * io.getBlockSize(),
			Files.size(file));

		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);

		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testRecover2LevelsCorrupted() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 + 1;

		TreeAddressTranslation tat = getTranslation();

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

		tat.close(io);

		Assert.assertEquals(4 * io.getBlockSize(), Files.size(file));

		Block b = bf.create(io.getBlockSize());
		io.readBlock(io.getNumberOfBlocks() - 1, b);
		// Invalid level
		b.getBytes().putInt(1, 2);
		io.writeBlock(io.getNumberOfBlocks() - 1, b);

		Assert.assertEquals(4 * io.getBlockSize(), Files.size(file));

		// We expect the first block to be recovered, since we test without macro-blocks
		// That provide the missing mappings.
		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);

		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}
		tat.close(io);
	}

	@Test
	public void testRecoverWithData() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize());

		long mbId = backend.reserve();
		MacroBlock mb = MacroBlock.create(bf, io.getBlockSize(), 0);

		TreeAddressTranslation tat = getTranslation();

		for (int i = 0; i < mappings; i++) {
			tat.updateTranslation(tat.reserveEntryId(), i + 42);
		}

		long id = tat.reserveEntryId();
		mb.addEntry(id, TestUtil.createBlock(bf, mappings, io.getBlockSize() / 4).getBytes());
		io.writeBlock(mbId, mb);
		tat.updateTranslation(id, mbId);

		for (int i = 0; i < mappings; i++) {
			Assert.assertTrue(tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);

		Assert.assertEquals(4 * io.getBlockSize(), Files.size(file));

		io.truncate(io.getNumberOfBlocks() - 1);

		Assert.assertEquals(3 * io.getBlockSize(), Files.size(file));

		// We expect the first block to be recovered, since we test without macro-blocks
		// That provide the missing mappings.
		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);

		tat = getTranslation();
		for (int i = 0; i < mappings - 1; i++) {
			Assert.assertTrue("Missing mapping: " + i, tat.contains(i));
			Assert.assertTrue(tat.isUpdateable(i));
			var get = tat.getTranslation(i);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(i + 42, get.getAsLong());
		}

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);
	}

	@Test
	public void testRecoverWithDataOnly() throws IOException {
		long mbId = backend.reserve();
		MacroBlock mb = MacroBlock.create(bf, io.getBlockSize(), 0);

		TreeAddressTranslation tat = getTranslation();

		long id = tat.reserveEntryId();
		mb.addEntry(id, TestUtil.createBlock(bf, 0, io.getBlockSize() / 4).getBytes());
		io.writeBlock(mbId, mb);
		tat.updateTranslation(id, mbId);

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);

		Assert.assertEquals(0L, mbId);

		io.truncate(1);

		tat = getTranslation();

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);

		tat = getTranslation();

		{
			Assert.assertTrue(tat.contains(id));
			Assert.assertTrue(tat.isUpdateable(id));
			var get = tat.getTranslation(id);
			Assert.assertTrue(get.isPresent());
			Assert.assertEquals(mbId, get.getAsLong());
		}

		tat.close(io);

	}

	@Test
	public void testTransientReserve() throws IOException {

		TreeAddressTranslation tat = getTranslation();
		for (long i = 0; i < 10; i++)
			tat.reserveEntryId();

		tat.updateTranslation(5, 42);

		tat.close(io);

		tat = getTranslation();

		Assert.assertEquals(6, tat.reserveEntryId());
	}

	@Test(expected = IOException.class)
	public void testGetBackendFailure() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) * 2 +
			TranslationBlock.getMappingsPerBlock(io.getBlockSize()) + 1;

		TreeAddressTranslation tat = getTranslation();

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

		tat.close(io);

		backend.setFailOnNextCall();
		tat = getTranslation();
		tat.getTranslation(0L);
	}

	@Test(expected = IOException.class)
	public void testUpdateRolloverBackendFailure() throws IOException {
		final int mappings = TranslationBlock.getMappingsPerBlock(io.getBlockSize()) *
			TranslationBlock.getMappingsPerBlock(io.getBlockSize());

		TreeAddressTranslation tat = getTranslation();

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

		backend.setFailIn(3);
		long id = tat.reserveEntryId();
		tat.updateTranslation(id, id + 42);
	}

}
