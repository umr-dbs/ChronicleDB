package de.umr.chronicledb.common.concurrency;

import java.util.concurrent.ConcurrentHashMap;

/**
 * A small overhead dynamic mutex. This is helpful to lock instances based on a
 * unique key for a dynamic key-set.
 */
public class FineGrainedMutex<Key> {

	// TODO: Good value?
	private final ConcurrentHashMap<Key, Boolean> mutex =
		new ConcurrentHashMap<>(2 * Runtime.getRuntime().availableProcessors());

	/**
	 * Atomically executes the given action. All thready trying to invoke this
	 * method with the same key are blocked.
	 * 
	 * @param key
	 *            The key to lock.
	 * @param action
	 *            The action to compute.
	 */
	public final void executeAtomically(Key key, Runnable action) {
		mutex.compute(key, (k, old) -> {
			action.run();
			return null;
		});
	}
}
