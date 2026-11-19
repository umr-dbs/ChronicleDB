package de.umr.chronicledb.io.util;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Assert;

import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;

/**
 * 
 */
public final class TestUtil {

	private TestUtil() {
	}

	public static final Path TEST_ROOT_DIR = Paths.get(System.getProperty("user.home"), "chronicle-next-tests", "io");

	public static Block createBlock(BlockFactory bf, final long id, int size) {
		Block result = bf.create(size);
		ByteBuffer bytes = result.getBytes();
		for (long i = id; bytes.remaining() >= Long.BYTES; i++)
			bytes.putLong(i);
		return result;
	}

	public static void validateReadBlock(Block expected, Block read) {

		Assert.assertEquals(expected.getBytes(), read.getBytes());

		ByteBuffer exp = expected.getBytes();
		ByteBuffer act = read.getBytes();

		while (exp.hasRemaining()) {
			Assert.assertEquals(exp.get(), act.get());
		}
	}

}
