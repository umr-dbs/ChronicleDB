package de.umr.chronicledb.io.container.impl.block;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

public class PersistentBitmapTest {

	private final Path	filePath			= Paths.get(System.getProperty("user.home"), "bitmap.bin");

	private final int	defaultBlockSize	= 1024;

	@After
	public void tearDown() throws Exception {
		Files.deleteIfExists(filePath);
	}

	@Test
	public void testOpen() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(defaultBlockSize, Files.size(filePath));
		}
	}

	@Test
	public void testReOpenTruncate() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(defaultBlockSize, Files.size(filePath));

			bmp.set(42);

			Assert.assertTrue(bmp.isSet(42));

			bmp.set(defaultBlockSize * Byte.SIZE + 42);

			Assert.assertTrue(bmp.isSet(defaultBlockSize * Byte.SIZE + 42));

			bmp.unset(defaultBlockSize * Byte.SIZE + 42);

			Assert.assertFalse(bmp.isSet(defaultBlockSize * Byte.SIZE + 42));
		}

		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(2 * defaultBlockSize, Files.size(filePath));

		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(bmp.isOpen());
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(defaultBlockSize, Files.size(filePath));

		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(bmp.isSet(42));
			Assert.assertFalse(bmp.isSet(defaultBlockSize * Byte.SIZE + 42));
		}

	}

	@Test(expected = IOException.class)
	public void testDoubleOpen() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(Files.exists(filePath));
			Assert.assertEquals(defaultBlockSize, Files.size(filePath));

			try (PersistentBitmap bmp2 = new PersistentBitmap(filePath, defaultBlockSize)) {
				Assert.fail();
			}
		}
	}

	@Test(expected = IOException.class)
	public void testCorruptedFile() throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(filePath.toFile(), "rw")) {
			raf.setLength(defaultBlockSize - 1);
		}
		catch (IOException ioex) {
			Assert.fail();
		}

		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.fail();
		}
	}

	@Test
	public void testDoubleClose() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(bmp.isOpen());
			bmp.close();
			Assert.assertFalse(bmp.isOpen());
			bmp.close();
			Assert.assertFalse(bmp.isOpen());
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testUseAfterClose() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.close();
			bmp.isSet(1L);
		}
	}

	@Test
	public void testSet() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long toSet = 1337L;

			bmp.set(toSet);

			for (long id = 0L; id < defaultBlockSize * Byte.SIZE; id++) {
				if ( id == toSet )
					Assert.assertTrue(bmp.isSet(id));
				else
					Assert.assertFalse(bmp.isSet(id));
			}
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testSetOnClosedFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.close();
			bmp.set(1337L);
		}
	}

	@Test
	public void testUnset() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long toSet = 1337L;

			bmp.set(toSet);

			for (long id = 0L; id < defaultBlockSize * Byte.SIZE; id++) {
				if ( id == toSet )
					Assert.assertTrue(bmp.isSet(id));
				else
					Assert.assertFalse(bmp.isSet(id));
			}

			bmp.unset(toSet);

			for (long id = 0L; id < defaultBlockSize * Byte.SIZE; id++) {
				Assert.assertFalse(bmp.isSet(id));
			}

		}
	}

	@Test(expected = IllegalStateException.class)
	public void testUnsetOnClosedFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.close();
			bmp.unset(1337L);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetOnClosedFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.close();
			bmp.isSet(1337L);
		}
	}

	@Test
	public void testRollOver() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long set1 = 1337L;
			long set2 = set1 + defaultBlockSize * Byte.SIZE;

			bmp.set(set1);

			Assert.assertTrue(bmp.isSet(set1));

			bmp.set(set2);

			Assert.assertTrue(bmp.isSet(set2));

			// Another switch
			Assert.assertTrue(bmp.isSet(set1));
			Assert.assertTrue(bmp.isSet(set2));

			// Check all
			for (long id = 0L; id < 2 * defaultBlockSize * Byte.SIZE; id++) {
				if ( id == set1 || id == set2 )
					Assert.assertTrue(bmp.isSet(id));
				else
					Assert.assertFalse(bmp.isSet(id));
			}
		}
	}

	@Test
	public void testDelete() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long set1 = 1337L;
			long set2 = set1 + defaultBlockSize * Byte.SIZE;
			bmp.set(set1);
			bmp.set(set2);

			Assert.assertEquals(2 * defaultBlockSize, Files.size(filePath));
			bmp.close();
			bmp.delete();
		}
		Assert.assertFalse(Files.exists(filePath));
	}

	@Test(expected = IllegalStateException.class)
	public void testDeleteOnOpenFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.delete();
		}
		Assert.assertTrue(Files.exists(filePath));
	}

	@Test
	public void testReOpen() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long set1 = 1337L;
			long set2 = set1 + defaultBlockSize * Byte.SIZE;

			bmp.set(set1);
			bmp.set(set2);

			// Check all
			for (long id = 0L; id < 2 * defaultBlockSize * Byte.SIZE; id++) {
				if ( id == set1 || id == set2 )
					Assert.assertTrue(bmp.isSet(id));
				else
					Assert.assertFalse(bmp.isSet(id));
			}
		}

		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			long set1 = 1337L;
			long set2 = set1 + defaultBlockSize * Byte.SIZE;

			bmp.set(set1);
			bmp.set(set2);

			// Check all
			for (long id = 0L; id < 2 * defaultBlockSize * Byte.SIZE; id++) {
				if ( id == set1 || id == set2 )
					Assert.assertTrue(bmp.isSet(id));
				else
					Assert.assertFalse(bmp.isSet(id));
			}
		}
	}

	@Test
	public void getMaxIdNewFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(-1L, bmp.getMaxSetBitOnOpen());
		}
	}

	@Test
	public void getMaxIdEmptyFile() throws IOException {
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertTrue(bmp.isOpen());
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(defaultBlockSize, Files.size(filePath));
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(-1L, bmp.getMaxSetBitOnOpen());
		}
	}

	@Test
	public void getMaxIdOk() throws IOException {
		final long id1 = 42L;
		final long id2 = 1337L;
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.set(id1);
			bmp.set(id2);
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(defaultBlockSize, Files.size(filePath));
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(id2, bmp.getMaxSetBitOnOpen());
			Assert.assertTrue(bmp.isSet(id1));
			Assert.assertTrue(bmp.isSet(id2));
		}
	}

	@Test
	public void getMaxIdBoundary() throws IOException {
		final long id = defaultBlockSize * Byte.SIZE - 1;
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.set(id);
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(defaultBlockSize, Files.size(filePath));
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(id, bmp.getMaxSetBitOnOpen());
			Assert.assertTrue(bmp.isSet(id));
		}
	}

	@Test
	public void getMaxIdBoundaryPlusOne() throws IOException {
		final long id = defaultBlockSize * Byte.SIZE;
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.set(id);
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(2 * defaultBlockSize, Files.size(filePath));
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(id, bmp.getMaxSetBitOnOpen());
			Assert.assertTrue(bmp.isSet(id));
		}
	}

	@Test
	public void getMaxIdBoundaryShrinkOnTruncate() throws IOException {
		final long id = 1337L;
		final long id2 = defaultBlockSize * Byte.SIZE;
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			bmp.set(id);
			Assert.assertTrue(bmp.isSet(id));
			bmp.set(id2);
			Assert.assertTrue(bmp.isSet(id2));
			bmp.unset(id2);
			Assert.assertFalse(bmp.isSet(id2));
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(2 * defaultBlockSize, Files.size(filePath));
		try (PersistentBitmap bmp = new PersistentBitmap(filePath, defaultBlockSize)) {
			Assert.assertEquals(id, bmp.getMaxSetBitOnOpen());
			Assert.assertTrue(bmp.isSet(id));
		}
		Assert.assertTrue(Files.exists(filePath));
		Assert.assertEquals(defaultBlockSize, Files.size(filePath));
	}

}
