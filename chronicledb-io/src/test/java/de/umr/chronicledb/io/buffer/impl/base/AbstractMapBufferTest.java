package de.umr.chronicledb.io.buffer.impl.base;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.buffer.Buffer.ModResult;
import de.umr.chronicledb.io.buffer.Buffer.ReadOnly;
import de.umr.chronicledb.io.buffer.Buffer.Writable;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;
import de.umr.chronicledb.io.util.BufferTestBackend;
import de.umr.chronicledb.io.util.BufferTestEviction;
import de.umr.chronicledb.io.util.BulkOperationIOException;
import de.umr.chronicledb.io.util.BulkOperationRuntimeException;
import de.umr.chronicledb.io.util.BufferTestBackend.BackendStats;
import de.umr.chronicledb.io.util.BufferTestEviction.EvictionStats;

/**
 * 
 */
public abstract class AbstractMapBufferTest {

	protected final int					capacity	= 100;

	protected BufferTestBackend<Long>	backend;

	protected BufferTestEviction		eviction;

	@Before
	public void setUp() {
		this.backend = new BufferTestBackend<>();
		this.eviction = new BufferTestEviction();
	}

	protected abstract Buffer<Long, Long> getBuffer(int maxSize, ConcurrentBufferBackend<Long, Long> backend,
		ConcurrentEvictionStrategy<Long> strategy);

	///////////////////////////////////////// Ensure closed //////////////////////////////////////

	@Test(expected = IllegalStateException.class)
	public void testGetCapacityClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.getCapacity();
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetUsedCapacityClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.getUsedCapacity();
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetRemainingCapacityClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.getRemainingCapacity();
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.get(42L);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testGetReadOnlyClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.getReadOnlyInstance(42L);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testAttachClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.attach(42L, 1337L, true);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testFlushKeyClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.flush(42L);
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testFlushClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.flush();
		}
	}

	@Test
	public void testDoubleClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			buffer.close();
			buffer.close();
		}
	}

	@Test
	public void testIsClosed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			Assert.assertTrue(buffer.isOpen());
			buffer.close();
			Assert.assertFalse(buffer.isOpen());
		}
	}

	///////////////////////////////////////// GET ////////////////////////////////////

	final BiFunction<Buffer<Long, Long>, Long, Optional<Managed<Long, Long>>> getFunc = (t, u) -> {
		try {
			return t.get(u);
		}
		catch (IOException ex) {
			throw new WrappingIOException(ex);
		}
	};

	@Test
	public void testGetFetchPresent() throws Exception {
		testGetFetchPresent(getFunc, (Managed<Long, Long> m) -> m.get(x -> x));
	}

	@Test
	public void testGetFetchNotPresent() throws IllegalStateException, IOException {
		testGetFetchNotPresent(getFunc);
	}

	@Test
	public void testGetFetchBackendClosed() throws IllegalStateException {
		testGetFetchBackendClosed(getFunc);
	}

	@Test
	public void testGetFetchBackendFail() throws IllegalStateException, IOException {
		testGetFetchBackendFail(getFunc);
	}

	///////////////////////////////////////// GET READ-ONLY ////////////////////////////////////

	final BiFunction<Buffer<Long, Long>, Long, Optional<ReadOnly<Long, Long>>> getROFunc = (t, u) -> {
		try {
			return t.getReadOnlyInstance(u);
		}
		catch (IOException ex) {
			throw new WrappingIOException(ex);
		}
	};

	@Test
	public void testGetROFetchPresent() throws Exception {
		testGetFetchPresent(getROFunc, ReadOnly::getValue);
	}

	@Test
	public void testGetROFetchNotPresent() throws IllegalStateException, IOException {
		testGetFetchNotPresent(getROFunc);
	}

	@Test
	public void testGetROFetchBackendClosed() throws IllegalStateException {
		testGetFetchBackendClosed(getROFunc);
	}

	@Test
	public void testGetROFetchBackendFail() throws IllegalStateException, IOException {
		testGetFetchBackendFail(getROFunc);
	}

	///////////////////////////////////////// GET READ-ONLY ////////////////////////////////////

	final BiFunction<Buffer<Long, Long>, Long, Optional<Writable<Long, Long>>> getWFunc = (t, u) -> {
		try {
			return t.getWritableInstance(u);
		}
		catch (IOException ex) {
			throw new WrappingIOException(ex);
		}
	};

	@Test
	public void testGetWFetchPresent() throws Exception {
		testGetFetchPresent(getWFunc, (Writable<Long, Long> m) -> m.get(x -> x));
	}

	@Test
	public void testGetWFetchNotPresent() throws IllegalStateException, IOException {
		testGetFetchNotPresent(getWFunc);
	}

	@Test
	public void testGetWFetchBackendClosed() throws IllegalStateException {
		testGetFetchBackendClosed(getWFunc);
	}

	@Test
	public void testGetWFetchBackendFail() throws IllegalStateException, IOException {
		testGetFetchBackendFail(getWFunc);
	}

	///////////////////////////////////////// GET HELPERS ////////////////////////////////////

	private <T extends AutoCloseable> void testGetFetchPresent(BiFunction<Buffer<Long, Long>, Long, Optional<T>> fetch,
		Function<T, Long> getValue) throws Exception {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long id = backend.insert(value);

			validateBackendStats(id, true, true, 0, 0, 0, 0);
			validateEvictionStats(id, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = fetch.apply(buffer, id);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, getValue.apply(chk.get()));
			chk.get().close();

			validateBackendStats(id, true, true, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			chk = fetch.apply(buffer, id);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, getValue.apply(chk.get()));
			chk.get().close();

			validateBackendStats(id, true, true, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testGetDeleted() throws Exception {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long id = backend.insert(value);

			validateBackendStats(id, true, true, 0, 0, 0, 0);
			validateEvictionStats(id, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(id);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));
			chk.get().modify(x -> ModResult.deleted());
			chk.get().close();

			validateBackendStats(id, true, true, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			chk = buffer.get(id);

			Assert.assertFalse(chk.isPresent());
			validateBackendStats(id, true, true, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	private <T extends AutoCloseable> void testGetFetchNotPresent(
		BiFunction<Buffer<Long, Long>, Long, Optional<T>> fetch) throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long id = 1L;

			validateBackendStats(id, false, false, 0, 0, 0, 0);
			validateEvictionStats(id, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var check = fetch.apply(buffer, id);

			Assert.assertFalse(check.isPresent());
			validateBackendStats(id, false, false, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			check = fetch.apply(buffer, id);

			Assert.assertFalse(check.isPresent());
			validateBackendStats(id, false, false, 1, 0, 0, 0);
			validateEvictionStats(id, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	private <T extends AutoCloseable> void testGetFetchBackendClosed(
		BiFunction<Buffer<Long, Long>, Long, Optional<T>> fetch) throws IllegalStateException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		long id = 1L;

		validateBackendStats(id, false, false, 0, 0, 0, 0);
		validateEvictionStats(id, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		backend.close();
		try {
			fetch.apply(buffer, id);
			Assert.fail();
		}
		catch (IllegalStateException e) {
			// Expected
		}

		validateBackendStats(id, false, false, 0, 0, 0, 0);
		validateEvictionStats(id, false, 0, 0, 0);
		validateCapacity(buffer, 0);
	}

	private <T extends AutoCloseable> void testGetFetchBackendFail(
		BiFunction<Buffer<Long, Long>, Long, Optional<T>> fetch) throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long id = 1L;

			validateBackendStats(id, false, false, 0, 0, 0, 0);
			validateEvictionStats(id, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			backend.setFailOnNextCall();
			try {
				fetch.apply(buffer, id);
				Assert.fail();
			}
			catch (WrappingIOException e) {
				Assert.assertNotNull(e.getCause());
			}

			validateBackendStats(id, false, false, 0, 0, 0, 0);
			validateEvictionStats(id, false, 0, 0, 0);
			validateCapacity(buffer, 0);
		}
	}

	///////////////////////////////////// ATTACH ////////////////////////////////

	@Test
	public void testAttachBackendClosed() throws IllegalStateException, IOException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		long key = backend.reserve();
		Long value = 42L;
		backend.close();

		validateBackendStats(key, true, false, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		try {
			buffer.attach(key, value, false);
			Assert.fail();
		}
		catch (IllegalStateException ioex) {
			// Expected
		}

		validateBackendStats(key, true, false, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);
	}

	@Test
	public void testAttachBackendFail() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = backend.reserve();
			Long value = 42L;

			validateBackendStats(key, true, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			backend.setFailOnNextCall();

			try {
				buffer.attach(key, value, false);
				Assert.fail();
			}
			catch (IOException ioex) {
				// Expected
			}

			validateBackendStats(key, true, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);
		}
	}

	@Test
	public void testAttachNoFlushOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = backend.reserve();
			Long value = 42L;

			validateBackendStats(key, true, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.attach(key, value, false);

			Assert.assertEquals(value, chk.get(x -> x));
			chk.close();

			validateBackendStats(key, true, false, 0, 1, 0, 0);
			validateEvictionStats(key, true, 1, 0, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testAttachFlushOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = backend.reserve();
			Long value = 42L;

			validateBackendStats(key, true, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.attach(key, value, true);

			Assert.assertEquals(value, chk.get(x -> x));
			chk.close();

			validateBackendStats(key, true, true, 0, 1, 1, 0);
			validateEvictionStats(key, true, 1, 0, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testAttachPreviouslyEmptyCachedOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = backend.reserve();
			Long value = 42L;

			validateBackendStats(key, true, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			Assert.assertFalse(buffer.get(key).isPresent());

			validateBackendStats(key, true, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			var chk = buffer.attach(key, value, false);

			Assert.assertEquals(value, chk.get(x -> x));
			chk.close();

			validateBackendStats(key, true, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testAttachBackendPresentFail() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			try {
				buffer.attach(key, value, false);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}

			validateBackendStats(key, true, true, 0, 1, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);
		}
	}

	@Test
	public void testAttachNotPresentFail() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = 0L;

			validateBackendStats(key, false, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			try {
				buffer.attach(key, value, false);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}

			validateBackendStats(key, false, false, 0, 1, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);
		}
	}

	@Test
	public void testAttachCachePresentFail() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));
			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			try {
				buffer.attach(key, value, false);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testReAttachDeleteNotFlushed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));
			chk.get().delete();
			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			try {
				buffer.attach(key, value + 1, false);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
			validateBackendStats(key, false, false, 1, 0, 0, 1);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testReAttachDeleteFlushed() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);

			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));
			chk.get().delete();
			chk.get().close();

			buffer.flush();

			validateBackendStats(key, false, false, 1, 0, 0, 1);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			try {
				buffer.attach(key, value + 1, false);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}

			validateBackendStats(key, false, false, 1, 0, 0, 1);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	///////////////////////////////////// FLUSH KEY ////////////////////////////////

	@Test
	public void testFlushBackendClosed() throws IllegalStateException, IOException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		Long value = 42L;
		Long newValue = 1337L;
		long key = backend.insert(value);

		validateBackendStats(key, true, true, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		var chk = buffer.get(key);
		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(value, chk.get().get(x -> x));

		chk.get().modify(x -> ModResult.replaced(newValue));

		chk.get().close();

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);

		backend.close();
		try {
			buffer.flush(key);
			Assert.fail();
		}
		catch (IllegalStateException ise) {
			// Expected
		}

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);
	}

	@Test
	public void testFlushBackendFails() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			backend.setFailOnNextCall();
			try {
				buffer.flush(key);
				Assert.fail();
			}
			catch (IOException ioe) {
				// Expected
			}

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushNoChangeOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.unmodified());
			Assert.assertEquals(value, chk.get().get(x -> x));
			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			buffer.flush(key);

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushChangedOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			buffer.flush(key);

			validateBackendStats(key, true, true, 1, 0, 1, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(newValue, chk.get().get(x -> x));
			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 1, 0);
			validateEvictionStats(key, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushDeletedOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.deleted());

			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			buffer.flush(key);

			validateBackendStats(key, false, false, 1, 0, 0, 1);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			chk = buffer.get(key);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key, false, false, 1, 0, 0, 1);
			validateEvictionStats(key, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushEmptyValueOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = 0L;

			var chk = buffer.get(key);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key, false, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			buffer.flush(key);

			validateBackendStats(key, false, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			chk = buffer.get(key);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key, false, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 2, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushUnmanagedValueOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key = 0L;

			validateBackendStats(key, false, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			buffer.flush(key);

			validateBackendStats(key, false, false, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key, false, false, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	///////////////////////////////////// FLUSH ALL ////////////////////////////////

	@Test
	public void testFlushAllBackendClosed() throws IllegalStateException, IOException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		Long value = 42L;
		Long newValue = 1337L;
		long key = backend.insert(value);

		validateBackendStats(key, true, true, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		var chk = buffer.get(key);
		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(value, chk.get().get(x -> x));

		chk.get().modify(x -> ModResult.replaced(newValue));

		chk.get().close();

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);

		backend.close();
		try {
			buffer.flush();
			Assert.fail();
		}
		catch (BulkOperationRuntimeException ioe) {
			// Expected
		}

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);
	}

	@Test
	public void testFlushAllBackendFails() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			backend.setFailOnNextCall();
			try {
				buffer.flush();
				Assert.fail();
			}
			catch (IOException ioe) {
				// Expected
			}

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);
		}
	}

	@Test
	public void testFlushAllOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long keyUnmodified = backend.insert(1L);
			long keyModified = backend.insert(2L);
			long keyDeleted = backend.insert(3L);
			long keyNotPresent = keyDeleted + 1;

			var keys = Arrays.asList(keyUnmodified, keyModified, keyDeleted);

			for (Long key : keys) {
				validateBackendStats(key, true, true, 0, 0, 0, 0);
				validateEvictionStats(key, false, 0, 0, 0);
			}

			validateBackendStats(keyNotPresent, false, false, 0, 0, 0, 0);
			validateEvictionStats(keyNotPresent, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(keyUnmodified);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.unmodified());
			chk.get().close();

			chk = buffer.get(keyModified);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.replaced(x + 1));
			chk.get().close();

			chk = buffer.get(keyDeleted);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.deleted());
			chk.get().close();

			chk = buffer.get(keyNotPresent);
			Assert.assertFalse(chk.isPresent());

			for (Long key : keys) {
				validateBackendStats(key, true, true, 1, 0, 0, 0);
				validateEvictionStats(key, true, 1, 1, 0);
			}

			validateBackendStats(keyNotPresent, false, false, 1, 0, 0, 0);
			validateEvictionStats(keyNotPresent, true, 1, 1, 0);
			validateCapacity(buffer, 4);

			buffer.flush();

			validateBackendStats(keyUnmodified, true, true, 1, 0, 0, 0);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyModified, true, true, 1, 0, 1, 0);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyDeleted, false, false, 1, 0, 0, 1);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyNotPresent, false, false, 1, 0, 0, 0);
			validateEvictionStats(keyNotPresent, true, 1, 1, 0);

			chk = buffer.get(keyUnmodified);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(1L, chk.get().get(x -> x).longValue());
			chk.get().close();

			chk = buffer.get(keyModified);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(3L, chk.get().get(x -> x).longValue());
			chk.get().close();

			chk = buffer.get(keyDeleted);
			Assert.assertFalse(chk.isPresent());

			chk = buffer.get(keyNotPresent);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(keyUnmodified, true, true, 1, 0, 0, 0);
			validateEvictionStats(keyUnmodified, true, 1, 2, 0);

			validateBackendStats(keyModified, true, true, 1, 0, 1, 0);
			validateEvictionStats(keyUnmodified, true, 1, 2, 0);

			validateBackendStats(keyDeleted, false, false, 1, 0, 0, 1);
			validateEvictionStats(keyUnmodified, true, 1, 2, 0);

			validateBackendStats(keyNotPresent, false, false, 1, 0, 0, 0);
			validateEvictionStats(keyNotPresent, true, 1, 2, 0);
		}
	}

	//////////////////////////////////// CLOSE //////////////////////////////////
	@Test
	public void testCloseOK() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long keyUnmodified = backend.insert(1L);
			long keyModified = backend.insert(2L);
			long keyDeleted = backend.insert(3L);
			long keyNotPresent = keyDeleted + 1;

			var keys = Arrays.asList(keyUnmodified, keyModified, keyDeleted);

			for (Long key : keys) {
				validateBackendStats(key, true, true, 0, 0, 0, 0);
				validateEvictionStats(key, false, 0, 0, 0);
			}

			validateBackendStats(keyNotPresent, false, false, 0, 0, 0, 0);
			validateEvictionStats(keyNotPresent, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(keyUnmodified);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.unmodified());
			chk.get().close();

			chk = buffer.get(keyModified);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.replaced(x + 1));
			chk.get().close();

			chk = buffer.get(keyDeleted);
			Assert.assertTrue(chk.isPresent());
			chk.get().modify(x -> ModResult.deleted());
			chk.get().close();

			chk = buffer.get(keyNotPresent);
			Assert.assertFalse(chk.isPresent());

			for (Long key : keys) {
				validateBackendStats(key, true, true, 1, 0, 0, 0);
				validateEvictionStats(key, true, 1, 1, 0);
			}

			validateBackendStats(keyNotPresent, false, false, 1, 0, 0, 0);
			validateEvictionStats(keyNotPresent, true, 1, 1, 0);
			validateCapacity(buffer, 4);

			buffer.close();

			validateBackendStats(keyUnmodified, true, true, 1, 0, 0, 0);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyModified, true, true, 1, 0, 1, 0);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyDeleted, false, false, 1, 0, 0, 1);
			validateEvictionStats(keyUnmodified, true, 1, 1, 0);

			validateBackendStats(keyNotPresent, false, false, 1, 0, 0, 0);
			validateEvictionStats(keyNotPresent, true, 1, 1, 0);
		}
	}

	@Test
	public void testCloseRemainingReference() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			try {
				buffer.close();
				Assert.fail();
			}
			catch (BulkOperationRuntimeException ioe) {
				// Expected
			}
			chk.get().close();
			// Even though referenced, flush should happen
			validateBackendStats(key, true, true, 1, 0, 1, 0);
			validateEvictionStats(key, true, 1, 1, 0);
		}
	}

	@Test
	public void testCloseBackendClosed() throws IllegalStateException, IOException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		Long value = 42L;
		Long newValue = 1337L;
		long key = backend.insert(value);

		validateBackendStats(key, true, true, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		var chk = buffer.get(key);
		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(value, chk.get().get(x -> x));

		chk.get().modify(x -> ModResult.replaced(newValue));
		chk.get().close();

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);

		backend.close();
		try {
			buffer.close();
			Assert.fail();
		}
		catch (BulkOperationRuntimeException rte) {
			// Expected
		}

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
	}

	@Test
	public void testCloseBackendClosedRemainingReference() throws IllegalStateException, IOException {
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		Long value = 42L;
		Long newValue = 1337L;
		long key = backend.insert(value);

		validateBackendStats(key, true, true, 0, 0, 0, 0);
		validateEvictionStats(key, false, 0, 0, 0);
		validateCapacity(buffer, 0);

		var chk = buffer.get(key);
		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(value, chk.get().get(x -> x));

		chk.get().modify(x -> ModResult.replaced(newValue));

		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
		validateCapacity(buffer, 1);

		backend.close();
		try {
			buffer.close();
			Assert.fail();
		}
		catch (BulkOperationRuntimeException rte) {
			// Expected
		}

		chk.get().close();
		validateBackendStats(key, true, true, 1, 0, 0, 0);
		validateEvictionStats(key, true, 1, 1, 0);
	}

	@Test
	public void testCloseBackendFails() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			chk.get().close();

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			backend.setFailOnNextCall();
			try {
				buffer.close();
				Assert.fail();
			}
			catch (BulkOperationIOException ioe) {
				// Expected
			}

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
		}
	}

	@Test
	public void testCloseBackendFailsRemainingReference() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			Long value = 42L;
			Long newValue = 1337L;
			long key = backend.insert(value);

			validateBackendStats(key, true, true, 0, 0, 0, 0);
			validateEvictionStats(key, false, 0, 0, 0);
			validateCapacity(buffer, 0);

			var chk = buffer.get(key);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(value, chk.get().get(x -> x));

			chk.get().modify(x -> ModResult.replaced(newValue));

			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
			validateCapacity(buffer, 1);

			backend.setFailOnNextCall();
			try {
				buffer.close();
				Assert.fail();
			}
			catch (BulkOperationIOException ioe) {
				// Expected
			}

			chk.get().close();
			validateBackendStats(key, true, true, 1, 0, 0, 0);
			validateEvictionStats(key, true, 1, 1, 0);
		}
	}

	///////////////////////////////////////// EVICT ////////////////////////////////////

	@Test
	public void testEvictUpdateOK() throws IllegalStateException, IOException {
		final int capacity = 1;
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key1 = backend.insert(1L);
			long key2 = backend.insert(2L);

			validateBackendStats(key1, true, true, 0, 0, 0, 0);
			validateEvictionStats(key1, false, 0, 0, 0);
			validateBackendStats(key2, true, true, 0, 0, 0, 0);
			validateEvictionStats(key2, false, 0, 0, 0);
			validateCapacity(buffer, 0, capacity);

			var chk = buffer.get(key1);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(1L, chk.get().get(x -> x).longValue());
			chk.get().modify(x -> ModResult.replaced(x + 1));
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
			chk.get().close();

			chk = buffer.get(key2);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
			chk.get().close();

			validateBackendStats(key1, true, true, 1, 0, 1, 0);
			validateEvictionStats(key1, false, 1, 1, 1);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 1, capacity);

			chk = buffer.get(key1);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
			chk.get().close();

			validateBackendStats(key1, true, true, 2, 0, 1, 0);
			validateEvictionStats(key1, true, 2, 2, 1);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, false, 1, 1, 1);
		}
	}

	@Test
	public void testEvictDeleteOK() throws IllegalStateException, IOException {
		final int capacity = 1;
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key1 = backend.insert(1L);
			long key2 = backend.insert(2L);

			validateBackendStats(key1, true, true, 0, 0, 0, 0);
			validateEvictionStats(key1, false, 0, 0, 0);
			validateBackendStats(key2, true, true, 0, 0, 0, 0);
			validateEvictionStats(key2, false, 0, 0, 0);
			validateCapacity(buffer, 0, capacity);

			var chk = buffer.get(key1);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(1L, chk.get().get(x -> x).longValue());
			chk.get().modify(x -> ModResult.deleted());
			chk.get().close();

			chk = buffer.get(key2);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
			chk.get().close();

			validateBackendStats(key1, false, false, 1, 0, 0, 1);
			validateEvictionStats(key1, false, 1, 1, 1);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 1, capacity);

			chk = buffer.get(key1);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key1, false, false, 2, 0, 0, 1);
			validateEvictionStats(key1, true, 2, 2, 1);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, false, 1, 1, 1);
		}
	}

	@Test
	public void testEvictEmptyOK() throws IllegalStateException, IOException {
		final int capacity = 1;
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key1 = 0L;
			long key2 = 1L;

			validateBackendStats(key1, false, false, 0, 0, 0, 0);
			validateEvictionStats(key1, false, 0, 0, 0);
			validateBackendStats(key2, false, false, 0, 0, 0, 0);
			validateEvictionStats(key2, false, 0, 0, 0);
			validateCapacity(buffer, 0, capacity);

			var chk = buffer.get(key1);
			Assert.assertFalse(chk.isPresent());

			chk = buffer.get(key2);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key1, false, false, 1, 0, 0, 0);
			validateEvictionStats(key1, false, 1, 1, 1);

			validateBackendStats(key2, false, false, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 1, capacity);

			chk = buffer.get(key1);
			Assert.assertFalse(chk.isPresent());

			validateBackendStats(key1, false, false, 2, 0, 0, 0);
			validateEvictionStats(key1, true, 2, 2, 1);

			validateBackendStats(key2, false, false, 1, 0, 0, 0);
			validateEvictionStats(key2, false, 1, 1, 1);
		}
	}

	@Test
	public void testEvictReferenced() throws IllegalStateException, IOException {
		final int capacity = 1;
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key1 = backend.insert(1L);
			long key2 = backend.insert(2L);

			validateBackendStats(key1, true, true, 0, 0, 0, 0);
			validateEvictionStats(key1, false, 0, 0, 0);
			validateBackendStats(key2, true, true, 0, 0, 0, 0);
			validateEvictionStats(key2, false, 0, 0, 0);
			validateCapacity(buffer, 0, capacity);

			var chk1 = buffer.get(key1);
			Assert.assertTrue(chk1.isPresent());
			Assert.assertEquals(1L, chk1.get().get(x -> x).longValue());

			var chk = buffer.get(key2);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());

			validateBackendStats(key1, true, true, 1, 0, 0, 0);
			validateEvictionStats(key1, true, 1, 1, 0);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 2, capacity);

			// Dereference second
			chk.get().close();

			chk = buffer.get(key1);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(1L, chk.get().get(x -> x).longValue());
			chk.get().close();

			validateBackendStats(key1, true, true, 1, 0, 0, 0);
			validateEvictionStats(key1, true, 1, 2, 0);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, false, 1, 1, 1);

			chk1.get().close();
		}
	}

	@Test
	public void testEvictBackendClosed() throws IllegalStateException, IOException {
		final int capacity = 1;
		Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction);

		long key1 = backend.insert(1L);
		long key2 = backend.insert(2L);

		validateBackendStats(key1, true, true, 0, 0, 0, 0);
		validateEvictionStats(key1, false, 0, 0, 0);
		validateBackendStats(key2, true, true, 0, 0, 0, 0);
		validateEvictionStats(key2, false, 0, 0, 0);
		validateCapacity(buffer, 0, capacity);

		var chk1 = buffer.get(key1);
		Assert.assertTrue(chk1.isPresent());
		Assert.assertEquals(1L, chk1.get().get(x -> x).longValue());

		var chk = buffer.get(key2);
		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
		chk.get().modify(x -> ModResult.replaced(x + 1));
		Assert.assertEquals(3L, chk.get().get(x -> x).longValue());

		validateBackendStats(key1, true, true, 1, 0, 0, 0);
		validateEvictionStats(key1, true, 1, 1, 0);

		validateBackendStats(key2, true, true, 1, 0, 0, 0);
		validateEvictionStats(key2, true, 1, 1, 0);

		validateCapacity(buffer, 2, capacity);

		// Dereference second
		chk.get().close();

		backend.close();

		try {
			buffer.get(key1);
			Assert.fail();
		}
		catch (IllegalStateException ise) {
			// Expected
		}
		validateBackendStats(key1, true, true, 1, 0, 0, 0);
		validateEvictionStats(key1, true, 1, 2, 0);

		validateBackendStats(key2, true, true, 1, 0, 0, 0);
		validateEvictionStats(key2, true, 1, 1, 0);

		validateCapacity(buffer, 2, capacity);
		chk1.get().close();
	}

	@Test
	public void testEvictBackendFails() throws IllegalStateException, IOException {
		final int capacity = 1;
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {

			long key1 = backend.insert(1L);
			long key2 = backend.insert(2L);

			validateBackendStats(key1, true, true, 0, 0, 0, 0);
			validateEvictionStats(key1, false, 0, 0, 0);
			validateBackendStats(key2, true, true, 0, 0, 0, 0);
			validateEvictionStats(key2, false, 0, 0, 0);
			validateCapacity(buffer, 0, capacity);

			var chk1 = buffer.get(key1);
			Assert.assertTrue(chk1.isPresent());
			Assert.assertEquals(1L, chk1.get().get(x -> x).longValue());

			var chk = buffer.get(key2);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(2L, chk.get().get(x -> x).longValue());
			chk.get().modify(x -> ModResult.replaced(x + 1));
			Assert.assertEquals(3L, chk.get().get(x -> x).longValue());

			validateBackendStats(key1, true, true, 1, 0, 0, 0);
			validateEvictionStats(key1, true, 1, 1, 0);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 2, capacity);

			// Dereference second
			chk.get().close();

			backend.setFailOnNextCall();

			try {
				buffer.get(key1);
				Assert.fail();
			}
			catch (IOException ioe) {
				// Expected
			}
			validateBackendStats(key1, true, true, 1, 0, 0, 0);
			validateEvictionStats(key1, true, 1, 2, 0);

			validateBackendStats(key2, true, true, 1, 0, 0, 0);
			validateEvictionStats(key2, true, 1, 1, 0);

			validateCapacity(buffer, 2, capacity);
			chk1.get().close();
		}
	}

	/////////////////////////// Managed //////////////////////
	@Test
	public void testManaged() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			Assert.assertTrue(m.isOpen());

			Assert.assertFalse(m.isDeleted());
			Assert.assertEquals(key, m.getKey().longValue());
			Assert.assertEquals(value, m.get(x -> x).longValue());

			m.replace(2L);
			Assert.assertEquals(2L, m.get(x -> x).longValue());

			m.modify(x -> ModResult.unmodified());
			Assert.assertEquals(2L, m.get(x -> x).longValue());

			m.close();
			Assert.assertFalse(m.isOpen());
		}
	}

	@Test
	public void testManagedGetAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			try {
				m.get(x -> x);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
		}
	}

	@Test
	public void testManagedModifyAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			try {
				m.delete();
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
		}
	}

	@Test
	public void testManagedGetKeyAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			Assert.assertEquals(key, m.getKey().longValue());
		}
	}

	@Test
	public void testManagedDoubleClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			m.close();
		}
	}

	@Test
	public void testManagedGetAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			try {
				m.get(x -> x);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
			m.close();
		}
	}

	@Test
	public void testManagedModifyAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			try {
				m.delete();
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
			m.close();
		}
	}

	@Test
	public void testManagedGetKeyAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.get(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			Assert.assertEquals(key, m.getKey().longValue());
			m.close();
		}
	}

	/////////////////////////// READ_ONLY ///////////////////
	@Test
	public void testReadOnlyDeleted() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			try (var w = buffer.getWritableInstance(key).orElseThrow()) {
				w.delete();
			}
			Assert.assertFalse(buffer.getReadOnlyInstance(key).isPresent());
		}
	}

	@Test
	public void testReadOnly() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getReadOnlyInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			Assert.assertTrue(m.isOpen());
			Assert.assertEquals(key, m.getKey().longValue());
			Assert.assertEquals(value, m.getValue().longValue());
			m.close();
			Assert.assertFalse(m.isOpen());
		}
	}

	@Test
	public void testReadOnlyGetKeyAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getReadOnlyInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			Assert.assertEquals(key, m.getKey().longValue());
		}
	}

	@Test
	public void testReadOnlyGetValueAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getReadOnlyInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			try {
				m.getValue();
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
		}
	}

	@Test
	public void testReadOnlyDoubleClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getReadOnlyInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			m.close();
		}
	}

	/////////////////////////// WRITABLE //////////////////////
	@Test
	public void testWritableDeleted() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			try (var w = buffer.getWritableInstance(key).get()) {
				w.delete();
			}
			Assert.assertFalse(buffer.getWritableInstance(key).isPresent());
		}
	}

	@Test
	public void testWritable() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();

			Assert.assertTrue(m.isOpen());

			Assert.assertFalse(m.isDeleted());
			Assert.assertEquals(key, m.getKey().longValue());
			Assert.assertEquals(value, m.get(x -> x).longValue());

			m.replace(2L);
			Assert.assertEquals(2L, m.get(x -> x).longValue());

			m.modify(x -> ModResult.unmodified());
			Assert.assertEquals(2L, m.get(x -> x).longValue());

			m.close();

			Assert.assertFalse(m.isOpen());
		}
	}

	@Test
	public void testWritableGetAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			try {
				m.get(x -> x);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
		}
	}

	@Test
	public void testWritableModifyAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			try {
				m.delete();
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
		}
	}

	@Test
	public void testWritableGetKeyAfterClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			Assert.assertEquals(key, m.getKey().longValue());
		}
	}

	@Test
	public void testWritableDoubleClose() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.close();
			m.close();
		}
	}

	@Test
	public void testWritableGetAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			try {
				m.get(x -> x);
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
			m.close();
		}
	}

	@Test
	public void testWritableModifyAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			try {
				m.delete();
				Assert.fail();
			}
			catch (IllegalStateException ise) {
				// Expected
			}
			m.close();
		}
	}

	@Test
	public void testWritableGetKeyAfterDelete() throws IllegalStateException, IOException {
		try (Buffer<Long, Long> buffer = getBuffer(capacity, backend, eviction)) {
			long value = 1L;
			long key = backend.insert(value);

			var check = buffer.getWritableInstance(key);
			Assert.assertTrue(check.isPresent());

			var m = check.get();
			m.delete();
			Assert.assertEquals(key, m.getKey().longValue());
			m.close();
		}
	}

	///////////////////////////////////// HELPER ////////////////////////////////

	protected void validateBackendStats(long key, boolean updateable, boolean exists, long fetchCount,
		long containsCount, long updateCount, long removeCount) {
		BackendStats<Long> stats = backend.getStats(key);
		Assert.assertEquals(updateable, stats.isUpdateable());
		Assert.assertEquals(exists, stats.isPresent());
		Assert.assertEquals(fetchCount, stats.getFetchCalls());
		Assert.assertEquals(containsCount, stats.getContainsCalls());
		Assert.assertEquals(updateCount, stats.getUpdateCalls());
		Assert.assertEquals(removeCount, stats.getRemoveCalls());
	}

	protected void validateEvictionStats(long key, boolean exists, long addCount, long accessCount, long removeCount) {
		EvictionStats stats = eviction.getStats(key);
		Assert.assertEquals(exists, stats.isPresent());
		Assert.assertEquals(addCount, stats.getAddedCalls());
		Assert.assertEquals(accessCount, stats.getAccessedCalls());
		Assert.assertEquals(removeCount, stats.getRemovedCalls());
	}

	protected void validateCapacity(Buffer<Long, Long> buffer, int itemCount) {
		validateCapacity(buffer, itemCount, capacity);

	}

	protected void validateCapacity(Buffer<Long, Long> buffer, int itemCount, int capacity) {
		Assert.assertEquals(capacity, buffer.getCapacity());
		Assert.assertEquals(itemCount, buffer.getUsedCapacity());
		Assert.assertEquals(capacity - itemCount, buffer.getRemainingCapacity());
		Assert.assertEquals(itemCount, eviction.getKeyCount());
	}

}
