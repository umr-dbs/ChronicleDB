package de.umr.chronicledb.io.concurrent.buffer.impl.eviction;

import de.umr.chronicledb.io.buffer.impl.eviction.FIFOEvictionTest;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * 
 */
public class ConcurrentFIFOEvictionTest extends FIFOEvictionTest {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentEvictionStrategy<Long> getStrategy() {
		return new ConcurrentFIFOEviction<>();
	}

}
