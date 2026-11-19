package de.umr.chronicledb.io.raw.impl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collection;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.io.raw.impl.ByteBufferBlock;

@RunWith(Parameterized.class)
public class ByteBufferBlockTest {

	@Parameters(name = "blockSize={0}, direct={1}, endianess={2}")
	public static Collection<Object[]> data() {
		return Arrays.asList(new Object[][] {
			{ 8192, false, ByteOrder.BIG_ENDIAN },
			{ 8192, true, ByteOrder.BIG_ENDIAN },
			{ 8192, false, ByteOrder.LITTLE_ENDIAN },
			{ 8192, true, ByteOrder.LITTLE_ENDIAN },
		});
	}

	private final int		blockSize;

	private final boolean	direct;

	private final ByteOrder	order;

	public ByteBufferBlockTest(int blockSize, boolean direct, ByteOrder order) {
		this.blockSize = blockSize;
		this.direct = direct;
		this.order = order;
	}

	@Test
	public void testConstructor() {
		validate(new ByteBufferBlock(blockSize, order, direct));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testConstructorZeroBlockSize() {
		new ByteBufferBlock(0, order, direct);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testConstructorNegativeBlockSize() {
		new ByteBufferBlock(-blockSize, order, direct);
	}

	@Test
	public void testWrapperNoModification() {
		ByteBuffer buffer = createBuffer(blockSize, order, direct);
		validate(ByteBufferBlock.from(buffer, order, direct));
	}

	@Test
	public void testWrapperWrongOrder() {
		ByteBuffer buffer = createBuffer(blockSize,
			order == ByteOrder.LITTLE_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN, direct);
		validate(ByteBufferBlock.from(buffer, order, direct));
	}

	@Test
	public void testWrapperWrongType() {
		ByteBuffer buffer = createBuffer(blockSize, order, !direct);
		validate(ByteBufferBlock.from(buffer, order, direct));
	}

	@Test
	public void testWrapperWrongTypeAndOrder() {
		ByteBuffer buffer = createBuffer(blockSize,
			order == ByteOrder.LITTLE_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN, !direct);
		validate(ByteBufferBlock.from(buffer, order, direct));
	}

	@Test(expected = IllegalArgumentException.class)
	public void testWrapperEmptyBuffer() {
		ByteBuffer buffer = createBuffer(blockSize, order, direct);
		buffer.position(buffer.limit());
		ByteBufferBlock.from(buffer, order, direct);
	}

	private static ByteBuffer createBuffer(int blockSize, ByteOrder order, boolean direct) {
		return direct ? ByteBuffer.allocateDirect(blockSize).order(order) : ByteBuffer.allocate(blockSize).order(order);
	}

	private void validate(ByteBufferBlock block) {
		Assert.assertEquals(blockSize, block.getSize());
		ByteBuffer bytes = block.getBytes();
		Assert.assertEquals(blockSize, bytes.remaining());
		Assert.assertEquals(order, bytes.order());
		Assert.assertEquals(direct, bytes.isDirect());
	}

}
