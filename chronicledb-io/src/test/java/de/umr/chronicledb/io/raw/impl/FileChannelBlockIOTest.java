package de.umr.chronicledb.io.raw.impl;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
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

import de.umr.chronicledb.io.util.TestUtil;

@RunWith(Parameterized.class)
public class FileChannelBlockIOTest {

	@Parameters(name = "directIO={0}")
	public static Collection<Object[]> data() {
		return Arrays.asList(new Object[][] {
			/*{ true },*/ { false }
		});
	}

	private final Path		filePath	= TestUtil.TEST_ROOT_DIR.resolve("fileChannelBlockIO").resolve("data.bin");

	private final int		blockSize	= 8192;

	private final boolean	directIO;

	/**
	 * Creates a new BlockFileIOTest instance
	 */
	public FileChannelBlockIOTest(boolean directIO) {
		this.directIO = directIO;
	}

	@Before
	public void setUp() throws Exception {
		Files.createDirectories(filePath.getParent());
	}

	@After
	public void tearDown() throws Exception {
		Files.deleteIfExists(filePath);
	}

	@Test
	public void testOpen() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(0, Files.size(filePath));
		}
	}

	@Test(expected = IOException.class)
	public void testDoubleOpen() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(0, Files.size(filePath));

			try (FileChannelBlockIO bio2 = new FileChannelBlockIO(filePath, blockSize, directIO)) {
				Assert.fail();
			}
		}
	}

	@Test
	public void testOpenCorruptedFile() throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(filePath.toFile(), "rw")) {
			raf.setLength(blockSize - 1);
		}
		try {
			FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO);
			Assert.fail("Should not be able to open corrupted file.");
			bio.close();
		}
		catch (IOException ioex) {
			// Expected
		}
	}

	@Test
	public void testDoubleClose() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(0, Files.size(filePath));
			Assert.assertTrue(bio.isOpen());
			bio.close();
			Assert.assertFalse(bio.isOpen());
			bio.close();
			Assert.assertFalse(bio.isOpen());
		}
	}

	@Test
	public void testWriteSingleBlockOK() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);
			while (buffer.hasRemaining())
				buffer.put((byte) 42);

			buffer.rewind();

			bio.writeBlock(0, buffer);

			ByteBuffer check = ByteBuffer.allocate(blockSize);

			bio.readBlock(0, check);

			Assert.assertEquals(buffer, check);

		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testWriteNegativeID() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer check = ByteBuffer.allocate(blockSize);
			bio.writeBlock(-1L, check);
		}
	}

	@Test
	public void testWriteBeyondFileSize() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);
			while (buffer.hasRemaining())
				buffer.put((byte) 42);

			buffer.rewind();
			bio.writeBlock(0, buffer);
			buffer.rewind();
			bio.writeBlock(2, buffer);

			ByteBuffer check = ByteBuffer.allocate(blockSize);

			bio.readBlock(0, check);
			Assert.assertEquals(buffer, check);

			check.clear();
			bio.readBlock(2, check);
			Assert.assertEquals(buffer, check);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testReadNegativeID() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer check = ByteBuffer.allocate(blockSize);
			bio.readBlock(-1L, check);
		}
	}

	@Test
	public void testReadBeyondEOF() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer check = ByteBuffer.allocate(blockSize);
			try {
				bio.readBlock(0L, check);
				Assert.fail("Should not be able to read beyond file.");
			}
			catch (IOException ioex) {
				// Expected
			}
		}
	}

	@Test
	public void testReadBufferTooSmall() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);

			ByteBuffer check = ByteBuffer.allocate(blockSize - 1);
			try {
				bio.readBlock(0L, check);
				Assert.fail("Should not be able to read into too small buffer.");
			}
			catch (IOException ioex) {
				// Expected
			}
		}
	}

	@Test
	public void testReadBufferTooLarge() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);

			ByteBuffer check = ByteBuffer.allocate(blockSize + 1);
			try {
				bio.readBlock(0L, check);
				Assert.fail("Should not be able to read into too large buffer.");
			}
			catch (IOException ioex) {
				// Expected
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testReadFromClosedFile() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);
			bio.writeBlock(0, buffer);
			bio.close();
			bio.readBlock(0, buffer);
		}
	}

	@Test
	public void testWriteBufferTooSmall() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize - 1);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();

			try {
				bio.writeBlock(0, buffer);
				Assert.fail("Should not be able to write from too small buffer.");
			}
			catch (IOException ioex) {
				// Expected
			}

		}
	}

	@Test
	public void testWriteBufferTooLarge() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize + 1);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			try {
				bio.writeBlock(0, buffer);
				Assert.fail("Should not be able to write from too large buffer.");
			}
			catch (IOException ioex) {
				// Expected
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testWriteToClosedFile() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);
			bio.close();
			bio.writeBlock(0, buffer);
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testTruncateNegativeID() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);

			bio.truncate(-1L);
		}
	}

	@Test
	public void testTruncate() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);
			buffer.rewind();
			bio.writeBlock(1, buffer);
			buffer.rewind();
			bio.writeBlock(2, buffer);
			buffer.rewind();
			bio.writeBlock(3, buffer);
			buffer.rewind();
			bio.writeBlock(4, buffer);

			bio.truncate(3);

			ByteBuffer check = ByteBuffer.allocate(blockSize);
			bio.readBlock(2, check);

			Assert.assertEquals(buffer, check);

			try {
				bio.readBlock(3, check);
				Assert.fail("Block 3 should have been deleted via truncate.");
			}
			catch (IOException e) {
				// Expected
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testTruncateClosedFile() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			bio.close();
			bio.truncate(0);
		}
	}

	@Test
	public void testClear() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);
			buffer.rewind();
			bio.writeBlock(1, buffer);
			buffer.rewind();
			bio.writeBlock(2, buffer);
			buffer.rewind();
			bio.writeBlock(3, buffer);
			buffer.rewind();
			bio.writeBlock(4, buffer);

			bio.clear();

			ByteBuffer check = ByteBuffer.allocate(blockSize);

			try {
				bio.readBlock(0, check);
				Assert.fail("File should be empty after clear.");
			}
			catch (IOException e) {
				// Expected
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testClearClosedFile() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			bio.close();
			bio.clear();
		}
	}

	@Test
	public void testGetBlockSize() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertEquals(blockSize, bio.getBlockSize());
		}
	}

	@Test
	public void testGetPath() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertEquals(filePath, bio.getFilePath());
		}
	}

	@Test
	public void testGetNumberOfBlocks() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			ByteBuffer buffer = ByteBuffer.allocate(blockSize);

			Assert.assertEquals(0L, bio.getNumberOfBlocks());

			while (buffer.hasRemaining())
				buffer.put((byte) 42);
			buffer.rewind();
			bio.writeBlock(0, buffer);
			buffer.rewind();
			bio.writeBlock(1, buffer);
			buffer.rewind();
			bio.writeBlock(2, buffer);
			buffer.rewind();
			bio.writeBlock(3, buffer);
			buffer.rewind();
			bio.writeBlock(4, buffer);

			Assert.assertEquals(5L, bio.getNumberOfBlocks());
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetNumberOfBlocksClosedFile() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			bio.close();
			bio.clear();
		}
	}

	@Test
	public void testDelete() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			bio.close();
			Assert.assertTrue(Files.exists(filePath));
			bio.delete();
			Assert.assertFalse(Files.exists(filePath));
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testDeleteOpen() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertTrue(Files.exists(filePath));
			bio.delete();
		}
	}

	@Test
	public void testDoubleDelete() throws IOException {
		try (FileChannelBlockIO bio = new FileChannelBlockIO(filePath, blockSize, directIO)) {
			Assert.assertTrue(Files.exists(filePath));
			bio.close();
			bio.delete();
			Assert.assertFalse(Files.exists(filePath));
			bio.delete();
			Assert.assertFalse(Files.exists(filePath));
		}
	}

}
