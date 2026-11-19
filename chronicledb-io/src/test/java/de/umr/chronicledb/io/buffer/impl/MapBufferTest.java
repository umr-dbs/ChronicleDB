package de.umr.chronicledb.io.buffer.impl;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.impl.base.AbstractMapBufferTest;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * 
 */
public class MapBufferTest extends AbstractMapBufferTest {

	protected Buffer<Long, Long> getBuffer(int maxSize, ConcurrentBufferBackend<Long, Long> backend,
		ConcurrentEvictionStrategy<Long> strategy) {
		return new MapBuffer<>(maxSize, backend, strategy);
	}
}
