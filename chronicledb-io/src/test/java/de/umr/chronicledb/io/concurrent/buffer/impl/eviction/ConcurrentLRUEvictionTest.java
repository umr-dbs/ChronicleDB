package de.umr.chronicledb.io.concurrent.buffer.impl.eviction;

import de.umr.chronicledb.io.buffer.impl.eviction.LRUEvictionTest;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * 
 */
public class ConcurrentLRUEvictionTest extends LRUEvictionTest {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected ConcurrentEvictionStrategy<Long> getStrategy() {
		return new ConcurrentLRUEviction<>();
	}

}
