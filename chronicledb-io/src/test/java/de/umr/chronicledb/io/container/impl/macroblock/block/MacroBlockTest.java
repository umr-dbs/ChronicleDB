package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collection;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock.HeaderWrapper;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock.PartialEntryWrapper;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock.RegularEntryWrapper;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.TestUtil;

@RunWith(Parameterized.class)
public class MacroBlockTest {

	@Parameters(name = "validateAfterLoad={2}, copyOnGet={3}, direct={0}, endianess={1}")
	public static Collection<Object[]> data() {
		return Arrays.asList(new Object[][] {
			{ false, ByteOrder.BIG_ENDIAN, false, false },
			{ false, ByteOrder.BIG_ENDIAN, true, false },
			{ false, ByteOrder.BIG_ENDIAN, false, true },
			{ false, ByteOrder.BIG_ENDIAN, true, true },
			{ false, ByteOrder.LITTLE_ENDIAN, false, false },
			{ false, ByteOrder.LITTLE_ENDIAN, true, false },
			{ false, ByteOrder.LITTLE_ENDIAN, false, true },
			{ false, ByteOrder.LITTLE_ENDIAN, true, true }/*,
															{ true, ByteOrder.BIG_ENDIAN },
															{ false, ByteOrder.LITTLE_ENDIAN },
															{ true, ByteOrder.LITTLE_ENDIAN }*/
		});
	}

	private final int			mbSize		= 8192;

	private final int			blockSize	= 1024;

	private final float			spare		= 0.1f;

	private final boolean		copyOnGet;

	private final ByteOrder		order;

	private final boolean		direct;

	private final BlockFactory	bf;

	private final boolean		validateAfterLoad;

	/**
	 * Creates a new MacroBlockTest instance
	 */
	public MacroBlockTest(boolean direct, ByteOrder order, boolean validateAfterLoad, boolean copyOnGet) {
		this.order = order;
		this.direct = direct;
		this.validateAfterLoad = validateAfterLoad;
		this.copyOnGet = copyOnGet;
		this.bf = new ByteBufferBlockFactory(direct, order);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateIllegalBlockSize() {
		MacroBlock.create(bf, 0, spare);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateNegativeSpare() {
		MacroBlock.create(bf, mbSize, -1f);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidSpare() {
		MacroBlock.create(bf, mbSize, 1f);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateIllegalCapacity() {
		MacroBlock.create(new BlockFactory() {

			@Override
			public Block fromBytes(ByteBuffer buffer) {
				return null;
			}

			@Override
			public Block create(int blockSize) {
				ByteBuffer buffer = ByteBuffer.allocate(mbSize * 2);
				buffer.limit(mbSize);
				return new Block() {

					@Override
					public int getSize() {
						return buffer.remaining();
					}

					@Override
					public ByteBuffer getBytes() {
						return buffer.duplicate();
					}

				};
			}
		}, mbSize, 0.1f);
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  ADD ENTRY
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testAddInvalidBlockId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.addEntry(-1L, createBlock(0).getBytes());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testAddInvalidOverflowId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.addEntry(0L, createBlock(0).getBytes(), OptionalLong.of(-1L));
	}

	@Test(expected = IllegalStateException.class)
	public void testAddDuplicateId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb.addEntry(0L, createBlock(0).getBytes());
		mb = maybeLoad(mb);
		mb.addEntry(0L, createBlock(0).getBytes());
	}

	@Test
	public void testAddSingleBlock() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long id = 1;
		Block b = createBlock(id);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		mb = maybeLoad(mb);
		getAndValidate(mb, id, b);
	}

	@Test
	public void testAddSingleBlockWithOverflowId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long id = 1;
		Block b = createBlock(id);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes(), OptionalLong.of(2L)));
		mb = maybeLoad(mb);
		getAndValidate(mb, id, b);
	}

	@Test
	public void testAddMultipleBlocksNoOverflow() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	@Test
	public void testAddOverflowNoId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		Block b = createBlock(id, mbSize);
		mb = maybeLoad(mb);
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.addEntry(id, b.getBytes()));
	}

	@Test
	public void testAddOverflowWithId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block b = createBlock(id, mbSize);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, b.getBytes(), followUpId));
		mb = maybeLoad(mb);
		getAndValidate(mb, id, b, followUpId);
	}

	@Test
	public void testAddNoOverflowPossible() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		final long id = 0L;

		mb.discardSpare();
		int remaining = mb.getRemainingCapacity();

		Block b = createBlock(id, remaining - RegularEntryWrapper.HEADER_SIZE);
		Block b2 = createBlock(1L, remaining - RegularEntryWrapper.HEADER_SIZE);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));

		mb = maybeLoad(mb);

		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.addEntry(1L, b2.getBytes()));
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.addEntry(1L, b2.getBytes(), OptionalLong.of(2L)));
	}

	@Test
	public void testAddAdditionalOverflow() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block b = createBlock(id, mb.getRemainingCapacity());

		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, b.getBytes(), followUpId));
		getAndValidate(mb, id, b, followUpId);

		mb.discardSpare();

		mb = maybeLoad(mb);

		Assert.assertTrue(mb.getRemainingCapacity() > PartialEntryWrapper.HEADER_SIZE);
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.addEntry(id + 1, b.getBytes()));
	}

	@Test
	public void testAddAfterOverflow() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block b = createBlock(id, mb.getRemainingCapacity());

		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, b.getBytes(), followUpId));
		getAndValidate(mb, id, b, followUpId);

		mb.discardSpare();

		Assert.assertTrue(mb.getRemainingCapacity() > RegularEntryWrapper.HEADER_SIZE);
		Block b2 = createBlock(id + 1, mb.getRemainingCapacity() - RegularEntryWrapper.HEADER_SIZE);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id + 1, b2.getBytes()));

		mb = maybeLoad(mb);

		getAndValidate(mb, id, b, followUpId);
		getAndValidate(mb, id + 1, b2);
	}

	@Test
	public void testAddMultipleBlocksAddProlog() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(42L, ByteBuffer.allocate(blockSize)));

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(maybeLoad(mb), id, createBlock(id));
		}
	}

	@Test
	public void testAddMultipleBlocksRemoveProlog() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(42L, ByteBuffer.allocate(blockSize)));

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Assert.assertFalse(mb.removeProlog().isPresent());

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	@Test
	public void testAddMultipleBlocksUpdatePrologSameSize() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(42L, ByteBuffer.allocate(blockSize)));

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateProlog(42L, ByteBuffer.allocate(blockSize)));

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	@Test
	public void testAddMultipleBlocksUpdatePrologShrink() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(42L, ByteBuffer.allocate(blockSize)));

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateProlog(42L, ByteBuffer.allocate(blockSize / 2)));

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	@Test
	public void testAddMultipleBlocksUpdatePrologGrow() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(42L, ByteBuffer.allocate(blockSize / 2)));

		long[] ids = { 1, 2, 3, 4 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateProlog(42L, ByteBuffer.allocate(blockSize)));

		mb = maybeLoad(mb);

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  ENTRY INFO
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testGetEntryInfoIllegalId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb.getEntryInfo(-1L);
	}

	@Test
	public void testGetEntryInfoNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getEntryInfo(0L).isPresent());
	}

	@Test
	public void testGetEntryInfoRegular() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		Block b = createBlock(id);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));

		mb = maybeLoad(mb);

		Optional<MBEntryInfo> check = mb.getEntryInfo(id);

		Assert.assertTrue(check.isPresent());

		MBEntryInfo info = check.get();

		Assert.assertEquals(id, info.getId());
		Assert.assertEquals(b.getSize(), info.getLocalSize());
		Assert.assertEquals(b.getSize(), info.getSize());
		Assert.assertFalse(info.getFollowUpId().isPresent());
		Assert.assertFalse(info.isPartialEntry());
	}

	@Test
	public void testGetEntryInfoPartial() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);

		Block b = createBlock(id, mbSize);
		ByteBuffer blockBytes = b.getBytes();
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, blockBytes, followUpId));

		mb = maybeLoad(mb);

		Optional<MBEntryInfo> check = mb.getEntryInfo(id);

		Assert.assertTrue(check.isPresent());

		MBEntryInfo info = check.get();

		Assert.assertEquals(id, info.getId());
		Assert.assertEquals(blockBytes.position(), info.getLocalSize());
		Assert.assertEquals(b.getSize(), info.getSize());
		Assert.assertEquals(followUpId, info.getFollowUpId());
		Assert.assertTrue(info.isPartialEntry());
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  GET ENTRY
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testGetEntryIllegalId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb.getEntry(-1L, copyOnGet);
	}

	@Test
	public void testGetEntryNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getEntry(0L, copyOnGet).isPresent());
	}

	@Test
	public void testGetEntryRegular() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		Block b = createBlock(id);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		mb = maybeLoad(mb);
		getAndValidate(mb, id, b);
	}

	@Test
	public void testGetEntryPartial() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);

		Block b = createBlock(id, mbSize);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, b.getBytes(), followUpId));
		mb = maybeLoad(mb);
		getAndValidate(mb, id, b, followUpId);
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  REMOVE ENTRY
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testRemoveEntryIllegalId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.removeEntry(-1L);
	}

	@Test(expected = IllegalStateException.class)
	public void testRemoveEntryNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.removeEntry(0L);
	}

	@Test
	public void testRemoveEntryRegularSingle() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long id = 0;
		mb.discardSpare();
		final int capacity = mb.getRemainingCapacity();

		Block b = createBlock(id);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		getAndValidate(mb, id, b);

		Assert.assertFalse(mb.removeEntry(id).isPresent());

		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getEntry(id, copyOnGet).isPresent());
		Assert.assertEquals(0, mb.getEntryCount());
		Assert.assertEquals(capacity, mb.getRemainingCapacity());
	}

	@Test
	public void testRemoveEntryRegularMultiple() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		final long removeId = 3;
		final long[] ids = { 0, 1, 2, 3, 4, 5 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}

		Assert.assertFalse(mb.removeEntry(removeId).isPresent());

		mb = maybeLoad(mb);
		Assert.assertFalse(mb.containsEntry(removeId));
		Assert.assertEquals(ids.length - 1, mb.getEntryCount());

		for (long id : ids) {
			if ( id != removeId )
				getAndValidate(mb, id, createBlock(id));
		}
	}

	@Test
	public void testRemoveEntryPartialSingle() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb.discardSpare();
		long id = 0;
		OptionalLong followUpId = OptionalLong.of(2L);
		final int capacity = mb.getRemainingCapacity();

		Block b = createBlock(id, mbSize);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(id, b.getBytes(), followUpId));

		getAndValidate(mb, id, b, followUpId);

		Assert.assertEquals(followUpId, mb.removeEntry(id));

		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getEntry(id, copyOnGet).isPresent());
		Assert.assertEquals(0, mb.getEntryCount());
		Assert.assertEquals(capacity, mb.getRemainingCapacity());
	}

	@Test
	public void testRemoveEntryPartialMultiple() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long removeId = 4L;
		OptionalLong followUpId = OptionalLong.of(2L);

		long[] ids = { 0, 1, 2, 3 };
		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		Block b = createBlock(removeId, mbSize);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(removeId, b.getBytes(), followUpId));
		getAndValidate(mb, removeId, b, followUpId);

		Assert.assertEquals(followUpId, mb.removeEntry(removeId));

		mb = maybeLoad(mb);
		Assert.assertFalse(mb.containsEntry(removeId));
		Assert.assertEquals(ids.length, mb.getEntryCount());

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  UPDATE ENTRY
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateEntryIllegalId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.updateEntry(-1L, createBlock(0L).getBytes());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateEntryIllegalFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(0L, createBlock(0L).getBytes()));
		mb = maybeLoad(mb);
		mb.updateEntry(0L, createBlock(1L).getBytes(), OptionalLong.of(-1L));
	}

	@Test(expected = IllegalStateException.class)
	public void testUpdateEntryNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.updateEntry(0L, createBlock(0L).getBytes());
	}

	@Test
	public void testUpdateEntrySingleRegularOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(0L, createBlock(0L).getBytes()));
		getAndValidate(mb, 0, createBlock(0L));
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(0L, createBlock(1L).getBytes()));
		mb = maybeLoad(mb);
		getAndValidate(mb, 0, createBlock(1L));
	}

	@Test
	public void testUpdateEntrySingleRegularShrinkOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(0L, createBlock(0L).getBytes()));
		getAndValidate(mb, 0, createBlock(0L));
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(0L, createBlock(1L, blockSize / 2).getBytes()));
		mb = maybeLoad(mb);
		getAndValidate(mb, 0, createBlock(1L, blockSize / 2));
	}

	@Test
	public void testUpdateEntrySingleRegularGrowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(0L, createBlock(0L).getBytes()));
		getAndValidate(mb, 0, createBlock(0L));
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(0L, createBlock(1L, blockSize * 2).getBytes()));
		mb = maybeLoad(mb);
		getAndValidate(mb, 0, createBlock(1L, blockSize * 2));
	}

	@Test
	public void testUpdateEntrySingleRegularInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(0L, createBlock(0L).getBytes()));
		getAndValidate(mb, 0, createBlock(0L));
		mb = maybeLoad(mb);
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.updateEntry(0L, createBlock(1L, mbSize).getBytes()));
	}

	@Test
	public void testUpdateEntryMultipleRegularOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		final long updateId = 3;
		final long[] ids = { 0, 1, 2, 3, 4, 5 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(updateId, createBlock(42L).getBytes()));
		mb = maybeLoad(mb);

		for (long id : ids) {
			Block orig = id == updateId ? createBlock(42L) : createBlock(id);
			getAndValidate(mb, id, orig);
		}
	}

	@Test
	public void testUpdateEntryMultipleRegularShrinkOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		final long updateId = 3;
		final long[] ids = { 0, 1, 2, 3, 4, 5 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(updateId, createBlock(42L, blockSize / 2).getBytes()));
		mb = maybeLoad(mb);

		for (long id : ids) {
			Block orig = id == updateId ? createBlock(42L, blockSize / 2) : createBlock(id);
			getAndValidate(mb, id, orig);
		}
	}

	@Test
	public void testUpdateEntryMultipleRegularGrowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		final long updateId = 3;
		final long[] ids = { 0, 1, 2, 3, 4, 5 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}

		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(updateId, createBlock(42L, blockSize * 2).getBytes()));
		mb = maybeLoad(mb);

		for (long id : ids) {
			Block orig = id == updateId ? createBlock(42L, blockSize * 2) : createBlock(id);
			getAndValidate(mb, id, orig);
		}
	}

	@Test
	public void testUpdateEntryMultipleRegularInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long updateId = 3;
		long[] ids = { 0, 1, 2, 3, 4, 5 };

		for (long id : ids) {
			Block b = createBlock(id);
			Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(id, b.getBytes()));
		}

		for (long id : ids) {
			getAndValidate(mb, id, createBlock(id));
		}

		mb = maybeLoad(mb);

		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE,
			mb.updateEntry(updateId, createBlock(42L, mbSize).getBytes()));
	}

	// Partial entries
	@Test(expected = IllegalArgumentException.class)
	public void testUpdateEntrySingleInvalidFollowUp() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addEntry(0L, createBlock(0L, mbSize).getBytes(), OptionalLong.of(2)));
		getAndValidate(mb, 0, createBlock(0L, mbSize), OptionalLong.of(2));
		mb = maybeLoad(mb);
		mb.updateEntry(0L, createBlock(1L).getBytes(), OptionalLong.of(1));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateEntrySingleMissingFollowUp() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addEntry(0L, createBlock(0L, mbSize).getBytes(), OptionalLong.of(2)));
		getAndValidate(mb, 0, createBlock(0L, mbSize), OptionalLong.of(2));
		mb = maybeLoad(mb);
		mb.updateEntry(0L, createBlock(1L).getBytes());
	}

	@Test
	public void testUpdateEntrySinglePartialOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		OptionalLong followUpId = OptionalLong.of(1337);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(0L, createBlock(42L, mbSize).getBytes(), followUpId));
		getAndValidate(mb, 0, createBlock(42L, mbSize), followUpId);
		Assert.assertEquals(MBModResult.PARTIAL, mb.updateEntry(0L, createBlock(1337L, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		getAndValidate(mb, 0, createBlock(1337L, mbSize), followUpId);
	}

	@Test
	public void testUpdateEntrySingleRegularToRegularOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		OptionalLong followUpId = OptionalLong.of(1337);
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(0L, createBlock(42L, mbSize).getBytes(), followUpId));
		getAndValidate(mb, 0, createBlock(42L, mbSize), followUpId);
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateEntry(0L, createBlock(1337L).getBytes(), followUpId));
		mb = maybeLoad(mb);
		getAndValidate(mb, 0, createBlock(1337L));
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  ADD PROLOG
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testAddPrologInvalidId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.addProlog(-1, ByteBuffer.allocate(blockSize));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testAddPrologInvalidFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.addProlog(0L, ByteBuffer.allocate(blockSize), OptionalLong.of(-1L));
	}

	@Test
	public void testAddPrologInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.addProlog(0L, ByteBuffer.allocate(mbSize)));
	}

	@Test(expected = IllegalStateException.class)
	public void testAddPrologAlreadyPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long blockId = 42L;
		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		mb.addProlog(blockId, createBlock(blockId).getBytes());
	}

	@Test
	public void testAddPrologNoOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));

		mb = maybeLoad(mb);

		Optional<MBGetResult> check = mb.getProlog(blockId, ByteBuffer.allocate(blockSize));
		Assert.assertTrue(check.isPresent());
		Assert.assertFalse(check.get().getFollowUpId().isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(createBlock(blockId).getBytes(), check.get().getData().flip());
	}

	@Test
	public void testAddPrologOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		OptionalLong followUpId = OptionalLong.of(2L);

		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addProlog(blockId, createBlock(blockId, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		Optional<MBGetResult> check = mb.getProlog(blockId, ByteBuffer.allocate(mbSize));
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(followUpId, check.get().getFollowUpId());

		//Fill result
		check.get().getData().put(createBlock(blockId, mbSize).getBytes().position(check.get().getData().position()));

		Assert.assertEquals(createBlock(blockId, mbSize).getBytes(), check.get().getData().flip());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testAddPrologBlockIdMismatch() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		mb.getProlog(blockId + 1, ByteBuffer.allocate(blockSize));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testAddPrologBlockInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		long blockId = 42L;
		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		mb.getProlog(blockId + 1, ByteBuffer.allocate(blockSize - 1));
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  GET PROLOG INFO
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test
	public void testGetPrologInfoNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getPrologInfo().isPresent());
	}

	@Test
	public void testGetPrologInfoNoOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		Optional<MBPrologInfo> check = mb.getPrologInfo();
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertFalse(check.get().getFollowUpId().isPresent());
	}

	@Test
	public void testGetPrologInfoOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		OptionalLong followUpId = OptionalLong.of(2L);

		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addProlog(blockId, createBlock(blockId, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		Optional<MBPrologInfo> check = mb.getPrologInfo();
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(followUpId, check.get().getFollowUpId());
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  GET PROLOG 
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testGetPrologInvalidId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getProlog(-1L, ByteBuffer.allocate(blockSize)).isPresent());
	}

	@Test
	public void testGetPrologNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.getProlog(0L, ByteBuffer.allocate(blockSize)).isPresent());
	}

	@Test
	public void testGetPrologNoOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(blockSize);
		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertFalse(check.get().getFollowUpId().isPresent());
		Assert.assertEquals(createBlock(blockId).getBytes(), target.flip());
	}

	@Test
	public void testGetPrologOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addProlog(blockId, createBlock(blockId, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(mbSize);
		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(followUpId, check.get().getFollowUpId());

		//Fill result
		check.get().getData().put(createBlock(blockId, mbSize).getBytes().position(check.get().getData().position()));
		Assert.assertEquals(createBlock(blockId, mbSize).getBytes(), target.flip());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetPrologNoOverflowInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(blockSize - 1);
		mb.getProlog(blockId, target);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetPrologOverflowInsufficientSpace() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addProlog(blockId, createBlock(blockId, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(blockSize);
		mb.getProlog(blockId, target);
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  REMOVE PROLOG 
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalStateException.class)
	public void testRemovePrologNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.removeProlog();
	}

	@Test
	public void testRemovePrologNoOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, createBlock(blockId).getBytes()));
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.removeProlog().isPresent());
		Assert.assertFalse(mb.getPrologInfo().isPresent());
	}

	@Test
	public void testRemovePrologOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 42L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Assert.assertEquals(MBModResult.PARTIAL,
			mb.addProlog(blockId, createBlock(blockId, mbSize).getBytes(), followUpId));
		mb = maybeLoad(mb);
		Assert.assertEquals(followUpId, mb.removeProlog());
		Assert.assertFalse(mb.getPrologInfo().isPresent());
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  UPDATE PROLOG 
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalStateException.class)
	public void testUpdatePrologNotPresent() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.updateProlog(0L, ByteBuffer.allocate(blockSize));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologInvalidId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.updateProlog(-1L, ByteBuffer.allocate(blockSize));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologInvalidFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		mb.updateProlog(0L, ByteBuffer.allocate(blockSize), OptionalLong.of(-1L));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologBlockIdMismatch() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(0L, ByteBuffer.allocate(blockSize)));
		mb = maybeLoad(mb);
		mb.updateProlog(1L, ByteBuffer.allocate(blockSize));
	}

	@Test
	public void testUpdatePrologBothFitOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		Block oldBlock = createBlock(42L);
		Block newBlock = createBlock(1337L);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, oldBlock.getBytes()));
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateProlog(blockId, newBlock.getBytes()));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(newBlock.getSize());

		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertFalse(check.get().getFollowUpId().isPresent());
		Assert.assertEquals(newBlock.getBytes(), target.flip());
	}

	@Test
	public void testUpdatePrologNewFitsOldOverflewOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L, mbSize);
		Block newBlock = createBlock(1337L);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addProlog(blockId, oldBlock.getBytes(), followUpId));
		Assert.assertEquals(MBModResult.SUCCESS, mb.updateProlog(blockId, newBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);

		ByteBuffer target = ByteBuffer.allocate(newBlock.getSize());

		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertFalse(check.get().getFollowUpId().isPresent());
		Assert.assertEquals(newBlock.getBytes(), target.flip());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologNewFitsOldOverflewNoFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L, mbSize);
		Block newBlock = createBlock(1337L);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addProlog(blockId, oldBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);
		mb.updateProlog(blockId, newBlock.getBytes());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologNewFitsOldOverflewWrongFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L, mbSize);
		Block newBlock = createBlock(1337L);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addProlog(blockId, oldBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);
		mb.updateProlog(blockId, newBlock.getBytes(), OptionalLong.of(followUpId.getAsLong() + 1));
	}

	@Test
	public void testUpdatePrologNewOverflowsOldFittedOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L);
		Block newBlock = createBlock(1337L, mbSize);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, oldBlock.getBytes()));
		Assert.assertEquals(MBModResult.PARTIAL, mb.updateProlog(blockId, newBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(newBlock.getSize());

		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(followUpId, check.get().getFollowUpId());

		// Fill-up result
		check.get().getData().put(newBlock.getBytes().position(check.get().getData().position()));
		Assert.assertEquals(newBlock.getBytes(), target.flip());
	}

	@Test
	public void testUpdatePrologNewOverflowsOldFittedNoFollowUpId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		Block oldBlock = createBlock(42L);
		Block newBlock = createBlock(1337L, mbSize);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(blockId, oldBlock.getBytes()));
		mb = maybeLoad(mb);
		Assert.assertEquals(MBModResult.INSUFFICIENT_SPACE, mb.updateProlog(blockId, newBlock.getBytes()));
	}

	@Test
	public void testUpdatePrologBothOverflowOK() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L, mbSize);
		Block newBlock = createBlock(1337L, mbSize);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addProlog(blockId, oldBlock.getBytes(), followUpId));
		Assert.assertEquals(MBModResult.PARTIAL, mb.updateProlog(blockId, newBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);
		ByteBuffer target = ByteBuffer.allocate(newBlock.getSize());

		Optional<MBGetResult> check = mb.getProlog(blockId, target);
		Assert.assertTrue(check.isPresent());
		Assert.assertEquals(blockId, check.get().getId());
		Assert.assertEquals(followUpId, check.get().getFollowUpId());

		// Fill-up result
		check.get().getData().put(newBlock.getBytes().position(check.get().getData().position()));
		Assert.assertEquals(newBlock.getBytes(), target.flip());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdatePrologBothOverflowFollowUpIdMismatch() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long blockId = 0L;
		OptionalLong followUpId = OptionalLong.of(2L);
		Block oldBlock = createBlock(42L, mbSize);
		Block newBlock = createBlock(1337L, mbSize);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addProlog(blockId, oldBlock.getBytes(), followUpId));
		mb = maybeLoad(mb);
		mb.updateProlog(blockId, newBlock.getBytes(), OptionalLong.of(followUpId.getAsLong() + 1));
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  LOAD
	//
	//////////////////////////////////////////////////////////////////////////////

	@Test(expected = IllegalArgumentException.class)
	public void testLoadIllegalBlockSize() {
		ByteBuffer bytes = ByteBuffer.allocate(mbSize);
		MacroBlock.load(0, bf.fromBytes(bytes));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadTooLessBytes() {
		ByteBuffer bytes = ByteBuffer.allocate(mbSize - 1);
		MacroBlock.load(mbSize, bf.fromBytes(bytes));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadTooManyBytes() {
		ByteBuffer bytes = ByteBuffer.allocate(mbSize + 1);
		MacroBlock.load(mbSize, bf.fromBytes(bytes));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadBufferIllegalCapacityBytes() {
		ByteBuffer bytes =
			direct ? ByteBuffer.allocateDirect(mbSize + 1).order(order) : ByteBuffer.allocate(mbSize + 1).order(order);
		bytes.limit(mbSize);
		Assert.assertEquals(mbSize, bytes.remaining());
		Assert.assertEquals(mbSize + 1, bytes.capacity());
		MacroBlock.load(mbSize, new Block() {

			@Override
			public int getSize() {
				return bytes.remaining();
			}

			@Override
			public ByteBuffer getBytes() {
				return bytes;
			}
		});
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadIllegalMagic() {
		ByteBuffer bytes = ByteBuffer.allocate(mbSize);
		bytes.put(0, (byte) (MacroBlock.MAGIC_VALUE + 1));
		MacroBlock.load(mbSize, bf.fromBytes(bytes));
	}

	@Test
	public void testLoadEmptyNoOverflow() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		Assert.assertEquals(0, mb.getEntryCount());
		Assert.assertFalse(mb.hasProlog());

		Block copy = bf.create(mbSize);
		ByteBuffer target = copy.getBytes();
		target.put(mb.getBytes());

		MacroBlock mb2 = MacroBlock.load(mbSize, copy);
		Assert.assertEquals(0, mb2.getEntryCount());
		Assert.assertFalse(mb2.hasProlog());
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  AUX
	//
	//////////////////////////////////////////////////////////////////////////////
	@Test
	public void testGetInfoNoEntries() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		var info = mb.getInfo();

		Assert.assertFalse(info.getProlog().isPresent());
		Assert.assertTrue(info.getEntries().isEmpty());
	}

	@Test
	public void testGetInfo() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Block of = createBlock(0);

		mb.addProlog(0, of.getBytes());

		var res = MBModResult.SUCCESS;
		long id = 1;
		for (; res == MBModResult.SUCCESS; id++) {
			res = mb.addEntry(id, createBlock(id).getBytes(), OptionalLong.of(1337));
		}

		Assert.assertEquals(MBModResult.PARTIAL, res);

		mb = maybeLoad(mb);
		var info = mb.getInfo();

		Assert.assertTrue(info.getProlog().isPresent());
		Assert.assertEquals(0L, info.getProlog().get().getId());
		Assert.assertEquals(of.getSize(), info.getProlog().get().getSize());
		Assert.assertFalse(info.getProlog().get().getFollowUpId().isPresent());

		Assert.assertEquals(id - 1, info.getEntries().size());
		for (int i = 0; i < info.getEntries().size(); i++) {
			var e = info.getEntries().get(i);
			Assert.assertEquals(i + 1, e.getId());
		}
	}

	@Test
	public void testFitsPartiallyNoEntries() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertTrue(mb.fitsPartially());
	}

	@Test
	public void testFitsPartiallyExistingPartialEntry() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		Block b = createBlock(0, mbSize);
		OptionalLong followUpId = OptionalLong.of(2L);

		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(0, b.getBytes(), followUpId));
		mb = maybeLoad(mb);
		Assert.assertFalse(mb.fitsPartially());
	}

	@Test
	public void testGetSize() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertEquals(mbSize, mb.getSize());
	}

	@Test
	public void testBytes() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertEquals(mbSize, mb.getBytes().remaining());
	}

	@Test(expected = IllegalStateException.class)
	public void testInconsistentId() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertEquals(mbSize, mb.getBytes().remaining());
		mb.addEntry(0L, createBlock(0).getBytes());
		mb.addEntry(1L, createBlock(1).getBytes());

		ByteBuffer mbBytes = mb.getBytes();
		HeaderWrapper hw = new HeaderWrapper(mbBytes);
		RegularEntryWrapper rew = mb.new RegularEntryWrapper(hw.getEntriesStartOffset());
		rew.setId(-1L);

		MacroBlock.load(mbSize, bf.fromBytes(mbBytes));
	}

	@Test(expected = IllegalStateException.class)
	public void testInconsistentNegativeSize() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertEquals(mbSize, mb.getBytes().remaining());
		mb.addEntry(0L, createBlock(0).getBytes());
		mb.addEntry(1L, createBlock(1).getBytes());

		ByteBuffer mbBytes = mb.getBytes();
		HeaderWrapper hw = new HeaderWrapper(mbBytes);
		RegularEntryWrapper rew = mb.new RegularEntryWrapper(hw.getEntriesStartOffset());
		rew.setSize(-42);
		MacroBlock.load(mbSize, bf.fromBytes(mbBytes));
	}

	@Test(expected = IllegalStateException.class)
	public void testInconsistentSizeTooLarge() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);
		mb = maybeLoad(mb);
		Assert.assertEquals(mbSize, mb.getBytes().remaining());
		mb.addEntry(0L, createBlock(0).getBytes());
		mb.addEntry(1L, createBlock(1).getBytes());

		ByteBuffer mbBytes = mb.getBytes();
		HeaderWrapper hw = new HeaderWrapper(mbBytes);
		RegularEntryWrapper rew = mb.new RegularEntryWrapper(hw.getEntriesStartOffset());
		rew.setSize(Integer.MAX_VALUE);
		MacroBlock.load(mbSize, bf.fromBytes(mbBytes));
	}

	@SuppressWarnings("unused")
	@Test
	public void testResultToString() {
		MacroBlock mb = MacroBlock.create(bf, mbSize, spare);

		long prologId = 0;
		long fullId = 1;
		long partialId = 2;
		OptionalLong followUpId = OptionalLong.of(42L);
		Block prolog = createBlock(prologId);
		Block full = createBlock(fullId);
		Block partial = createBlock(partialId, mbSize);

		Assert.assertEquals(MBModResult.SUCCESS, mb.addProlog(prologId, prolog.getBytes()));
		Assert.assertEquals(MBModResult.SUCCESS, mb.addEntry(fullId, full.getBytes()));
		Assert.assertEquals(MBModResult.PARTIAL, mb.addEntry(partialId, partial.getBytes(), followUpId));

		String getPrologInfo = mb.getPrologInfo().orElseThrow().toString();
		String getProlog = mb.getProlog(prologId, ByteBuffer.allocate(prolog.getSize())).orElseThrow().toString();

		String getFullInfo = mb.getEntryInfo(fullId).orElseThrow().toString();
		String getFull = mb.getEntry(fullId, copyOnGet).orElseThrow().toString();

		String getPartialInfo = mb.getEntryInfo(partialId).orElseThrow().toString();
		String getPartial = mb.getEntry(partialId, copyOnGet).orElseThrow().toString();
	}

	//////////////////////////////////////////////////////////////////////////////
	//
	//  HELPER
	//
	//////////////////////////////////////////////////////////////////////////////

	private void getAndValidate(MacroBlock block, long id, Block original) {
		getAndValidate(block, id, original, OptionalLong.empty());
	}

	@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
	private void getAndValidate(MacroBlock block, long id, Block original, OptionalLong followUpId) {

		var check = block.getEntry(id, copyOnGet);

		Assert.assertTrue(block.containsEntry(id));
		Assert.assertTrue(check.isPresent());

		MBGetResult res = check.get();

		Assert.assertEquals(id, res.getId());
		Assert.assertEquals(followUpId.isPresent(), res.isPartial());

		if (res.isPartial()) {
			Assert.assertEquals(followUpId, res.getFollowUpId());
			Assert.assertTrue(res.getData().hasRemaining());
			// Add missing data
			res.getData().put(original.getBytes().position(res.getData().position()));
		}
		validateBlock(original, bf.fromBytes(res.getData().flip()));
	}

	private Block createBlock(long id) {
		return createBlock(id, blockSize);
	}

	private Block createBlock(final long id, int size) {
		return TestUtil.createBlock(bf, id, size);
	}

	private void validateBlock(Block expected, Block actual) {
		Assert.assertEquals(expected.getSize(), actual.getSize());
		Assert.assertEquals(expected.getBytes(), actual.getBytes());
	}

	private MacroBlock maybeLoad(MacroBlock current) {
		return validateAfterLoad ? MacroBlock.load(mbSize, current) : current;
	}

}
