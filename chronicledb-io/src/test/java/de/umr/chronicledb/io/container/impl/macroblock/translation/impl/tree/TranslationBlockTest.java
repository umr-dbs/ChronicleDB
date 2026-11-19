package de.umr.chronicledb.io.container.impl.macroblock.translation.impl.tree;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collection;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;

/**
 * 
 */
@RunWith(value = Parameterized.class)
public class TranslationBlockTest {

	@Parameters(name = "direct={0}, endianess={1}, reload={2}")
	public static Collection<Object[]> data() {
		return Arrays.asList(new Object[][] {
			{ false, ByteOrder.BIG_ENDIAN, false },
			{ true, ByteOrder.BIG_ENDIAN, false },
			{ false, ByteOrder.LITTLE_ENDIAN, false },
			{ true, ByteOrder.LITTLE_ENDIAN, false },
			{ false, ByteOrder.BIG_ENDIAN, true },
			{ true, ByteOrder.BIG_ENDIAN, true },
			{ false, ByteOrder.LITTLE_ENDIAN, true },
			{ true, ByteOrder.LITTLE_ENDIAN, true },
		});
	}

	private static final int	BLOCK_SIZE	= 512;

	private final BlockFactory	factory;

	private final boolean		reload;

	/**
	 * Creates a new TranslationBlockTest instance
	 */
	public TranslationBlockTest(boolean direct, ByteOrder order, boolean reload) {
		this.factory = new ByteBufferBlockFactory(direct, order);
		this.reload = reload;
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateNegativeStart() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);
		TranslationBlock.create(factory, BLOCK_SIZE, 0, -numMappings);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidStart() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);
		TranslationBlock.create(factory, BLOCK_SIZE, 0, numMappings + 1);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidStartLevel1() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);
		TranslationBlock.create(factory, BLOCK_SIZE, 1, numMappings);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidBlockSize() {
		TranslationBlock.create(factory, 44, 0, 0);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidCapacityTooSmall() {
		TranslationBlock.create(new BlockFactory() {

			@Override
			public Block fromBytes(ByteBuffer buffer) {
				return null;
			}

			@Override
			public Block create(int blockSize) {
				return new Block() {

					@Override
					public int getSize() {
						return blockSize;
					}

					@Override
					public ByteBuffer getBytes() {
						return ByteBuffer.allocate(blockSize - 1);
					}

				};
			}
		}, BLOCK_SIZE, 0, 0);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testCreateInvalidCapacityTooLarge() {
		TranslationBlock.create(new BlockFactory() {

			@Override
			public Block fromBytes(ByteBuffer buffer) {
				return null;
			}

			@Override
			public Block create(int blockSize) {
				return new Block() {

					@Override
					public int getSize() {
						return blockSize;
					}

					@Override
					public ByteBuffer getBytes() {
						return ByteBuffer.allocate(blockSize + 1);
					}

				};
			}
		}, BLOCK_SIZE, 0, 0);
	}

	@Test
	public void testCreateLevel0FirstBlock() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);

		tb = maybeReload(tb);

		Assert.assertEquals(BLOCK_SIZE, tb.getSize());
		Assert.assertEquals(BLOCK_SIZE, tb.getBytes().remaining());
		Assert.assertEquals(0, tb.getLevel());
		Assert.assertEquals(0, tb.getIdRangeBegin());
		Assert.assertEquals(numMappings, tb.getIdRangeEnd());
		Assert.assertEquals(1, tb.getEntryRange());

		for (int i = 0; i < numMappings; i++) {
			Assert.assertTrue(tb.isInMappedRange(i));
			Assert.assertFalse(tb.getTranslation(i).isPresent());
		}
		Assert.assertFalse(tb.isInMappedRange(numMappings));

	}

	@Test
	public void testCreateLevel0() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);

		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, numMappings);

		tb = maybeReload(tb);

		Assert.assertEquals(BLOCK_SIZE, tb.getSize());
		Assert.assertEquals(BLOCK_SIZE, tb.getBytes().remaining());
		Assert.assertEquals(0, tb.getLevel());
		Assert.assertEquals(numMappings, tb.getIdRangeBegin());
		Assert.assertEquals(2 * numMappings, tb.getIdRangeEnd());
		Assert.assertEquals(1, tb.getEntryRange());
		for (int i = numMappings; i < 2 * numMappings; i++) {
			Assert.assertTrue(tb.isInMappedRange(i));
			Assert.assertFalse(tb.getTranslation(i).isPresent());
		}
		Assert.assertFalse(tb.isInMappedRange(numMappings - 1));
		Assert.assertFalse(tb.isInMappedRange(2 * numMappings));
	}

	@Test
	public void testCreateLevel1() {
		final int numMappings = TranslationBlock.getMappingsPerBlock(BLOCK_SIZE);

		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 1, 0);

		tb = maybeReload(tb);

		Assert.assertEquals(BLOCK_SIZE, tb.getSize());
		Assert.assertEquals(BLOCK_SIZE, tb.getBytes().remaining());
		Assert.assertEquals(1, tb.getLevel());
		Assert.assertEquals(0, tb.getIdRangeBegin());
		Assert.assertEquals(numMappings * numMappings, tb.getIdRangeEnd());
		Assert.assertEquals(numMappings, tb.getEntryRange());
		for (int i = 0; i < numMappings * numMappings; i++) {
			Assert.assertTrue(tb.isInMappedRange(i));
			Assert.assertFalse(tb.getTranslation(i).isPresent());
		}
		Assert.assertFalse(tb.isInMappedRange(numMappings * numMappings));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadIllegalMagicByte() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb.getBytes().put(0, MacroBlock.MAGIC_VALUE);
		TranslationBlock.load(BLOCK_SIZE, tb);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadInvalidBlockSize() {
		TranslationBlock.load(44, factory.create(44));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testBlockSizeMismatchTooSmall() {
		TranslationBlock.load(BLOCK_SIZE, factory.create(BLOCK_SIZE - 1));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testBlockSizeMismatchTooLarge() {
		TranslationBlock.load(BLOCK_SIZE, factory.create(BLOCK_SIZE + 1));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadInvalidCapacityTooSmall() {
		TranslationBlock.load(BLOCK_SIZE, new BlockFactory() {

			@Override
			public Block fromBytes(ByteBuffer buffer) {
				return null;
			}

			@Override
			public Block create(int blockSize) {
				return new Block() {

					@Override
					public int getSize() {
						return blockSize;
					}

					@Override
					public ByteBuffer getBytes() {
						return ByteBuffer.allocate(blockSize - 1);
					}

				};
			}
		}.create(BLOCK_SIZE));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testLoadInvalidCapacityTooLarge() {
		TranslationBlock.load(BLOCK_SIZE, new BlockFactory() {

			@Override
			public Block fromBytes(ByteBuffer buffer) {
				return null;
			}

			@Override
			public Block create(int blockSize) {
				return new Block() {

					@Override
					public int getSize() {
						return blockSize;
					}

					@Override
					public ByteBuffer getBytes() {
						return ByteBuffer.allocate(blockSize + 1);
					}

				};
			}
		}.create(BLOCK_SIZE));
	}

	@Test
	public void testUpdate() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		for (long i = tb.getIdRangeBegin(); i < tb.getIdRangeEnd(); i++) {
			tb.updateTranslation(i, i * i);
		}

		tb = maybeReload(tb);

		for (long i = tb.getIdRangeBegin(); i < tb.getIdRangeEnd(); i++) {
			Assert.assertEquals(i * i, tb.getTranslationOrThrow(i));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testUpdateOutOfRange() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb.updateTranslation(tb.getIdRangeEnd(), 0);
	}

	@Test
	public void testRemove() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		for (long i = tb.getIdRangeBegin(); i < tb.getIdRangeEnd(); i++) {
			tb.updateTranslation(i, i * i);
		}

		tb.removeTranslation(7);

		tb = maybeReload(tb);

		for (long i = tb.getIdRangeBegin(); i < tb.getIdRangeEnd(); i++) {
			if ( i != 7 )
				Assert.assertEquals(i * i, tb.getTranslationOrThrow(i));
			else
				Assert.assertFalse(tb.getTranslation(i).isPresent());
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetOutOfRange() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		tb.getTranslation(tb.getIdRangeEnd());
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGetNotPresentThrow() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		tb.getTranslationOrThrow(tb.getIdRangeBegin());
	}

	@Test
	public void testGetNotPresent() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		Assert.assertFalse(tb.getTranslation(tb.getIdRangeBegin()).isPresent());
	}

	@Test
	public void testPrevPointer() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		Assert.assertFalse(tb.getPrevId().isPresent());

		tb.setPrevId(1337);
		tb = maybeReload(tb);
		Assert.assertTrue(tb.getPrevId().isPresent());
		Assert.assertEquals(1337L, tb.getPrevId().getAsLong());

		tb.unsetPrevId();
		tb = maybeReload(tb);
		Assert.assertFalse(tb.getPrevId().isPresent());
	}

	@Test
	public void testParentPrevPointer() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		Assert.assertFalse(tb.getParentPrevId().isPresent());

		tb.setParentPrevId(1337);
		tb = maybeReload(tb);
		Assert.assertTrue(tb.getParentPrevId().isPresent());
		Assert.assertEquals(1337L, tb.getParentPrevId().getAsLong());

		tb.unsetParentPrevId();
		tb = maybeReload(tb);
		Assert.assertFalse(tb.getParentPrevId().isPresent());
	}

	@Test
	public void testRegularBlock() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb = maybeReload(tb);
		Assert.assertTrue(TranslationBlock.isTranslationBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempRootBlock(tb));

		Assert.assertTrue(tb.isRegularBlock());
		Assert.assertFalse(tb.isTempBlock());
		Assert.assertFalse(tb.isTempRootBlock());
	}

	@Test
	public void testTempBlock() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb.setTempBlock();
		tb = maybeReload(tb);
		Assert.assertTrue(TranslationBlock.isTranslationBlock(tb));
		Assert.assertTrue(TranslationBlock.isTempBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempRootBlock(tb));

		Assert.assertFalse(tb.isRegularBlock());
		Assert.assertTrue(tb.isTempBlock());
		Assert.assertFalse(tb.isTempRootBlock());

		tb.setRegularBlock();
		tb = maybeReload(tb);
		Assert.assertTrue(TranslationBlock.isTranslationBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempRootBlock(tb));

		Assert.assertTrue(tb.isRegularBlock());
		Assert.assertFalse(tb.isTempBlock());
		Assert.assertFalse(tb.isTempRootBlock());

	}

	@Test
	public void testTempRootBlock() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb.setTempRootBlock();
		tb = maybeReload(tb);
		Assert.assertTrue(TranslationBlock.isTranslationBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempBlock(tb));
		Assert.assertTrue(TranslationBlock.isTempRootBlock(tb));

		Assert.assertFalse(tb.isRegularBlock());
		Assert.assertFalse(tb.isTempBlock());
		Assert.assertTrue(tb.isTempRootBlock());

		tb.setRegularBlock();
		tb = maybeReload(tb);
		Assert.assertTrue(TranslationBlock.isTranslationBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempBlock(tb));
		Assert.assertFalse(TranslationBlock.isTempRootBlock(tb));

		Assert.assertTrue(tb.isRegularBlock());
		Assert.assertFalse(tb.isTempBlock());
		Assert.assertFalse(tb.isTempRootBlock());
	}

	@Test
	public void testIllegalMagicValue() {
		TranslationBlock tb = TranslationBlock.create(factory, BLOCK_SIZE, 0, 0);
		tb.getBytes().put(0, MacroBlock.MAGIC_VALUE);
		Assert.assertFalse(TranslationBlock.isTranslationBlock(tb));
	}

	private TranslationBlock maybeReload(TranslationBlock in) {
		return reload ? TranslationBlock.load(in.getSize(), in) : in;
	}

}
