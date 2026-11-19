package de.umr.chronicledb.io.container.impl.macroblock.translation.impl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.io.container.impl.macroblock.block.MBEntryInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBModResult;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.impl.InMemoryAddressTranslation.AddressTranslationEntry;

/**
 * 
 */
public class InMemoryAddressTranslationTest extends BasicAddressTranslationTest {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected InMemoryAddressTranslation getTranslation() throws IOException {
		return InMemoryAddressTranslation.load(io, bf);
	}

	@Test
	public void testLoad() throws IOException {

		MacroBlock mb = MacroBlock.create(bf, io.getBlockSize(), 0);

		ByteBuffer data = ByteBuffer.allocate(io.getBlockSize() / 4);

		Map<Long, MBInfo> infos = new HashMap<>();

		for (long i = 1; i < 20; i += 2) {
			if ( mb.addEntry(i, data) == MBModResult.INSUFFICIENT_SPACE ) {
				long mbId = io.getNumberOfBlocks();
				io.writeBlock(mbId, mb);
				infos.put(mbId, mb.getInfo());
				mb = MacroBlock.create(bf, io.getBlockSize(), 0);
				mb.addEntry(i, data);
			}
			data.rewind();
		}
		io.writeBlock(io.getNumberOfBlocks(), mb);

		InMemoryAddressTranslation at = getTranslation();

		for (Entry<Long, MBInfo> e : infos.entrySet()) {
			for (MBEntryInfo ei : e.getValue().getEntries()) {
				var chk = at.getTranslation(ei.getId());
				Assert.assertTrue(chk.isPresent());
				Assert.assertEquals(e.getKey().longValue(), chk.getAsLong());
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testLoadMaxEntriesExceeded() throws IOException {

		MacroBlock mb = MacroBlock.create(bf, io.getBlockSize(), 0);

		ByteBuffer data = ByteBuffer.allocate(io.getBlockSize() / 4);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(Integer.MAX_VALUE + 1L, data));
		io.writeBlock(io.getNumberOfBlocks(), mb);

		getTranslation();
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadInvalidEntryId() {
		new AddressTranslationEntry(-1L, 2L);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadInvalidMacroBlockId() {
		new AddressTranslationEntry(0L, -1L);
	}

}
