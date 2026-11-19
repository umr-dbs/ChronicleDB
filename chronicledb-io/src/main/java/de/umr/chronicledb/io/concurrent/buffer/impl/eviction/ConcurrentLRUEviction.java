package de.umr.chronicledb.io.concurrent.buffer.impl.eviction;

import java.util.Iterator;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import de.umr.chronicledb.io.concurrent.buffer.ConcurrentEvictionStrategy;

/**
 * Implements a LRU (least recently used) eviction strategy. That is, the
 * element that was least recently accessed is removed first.
 * 
 * @param <Key>
 *            The key type of the corresponding buffer.
 */
public final class ConcurrentLRUEviction<Key> implements ConcurrentEvictionStrategy<Key> {

	private final AtomicInteger						entryCount	= new AtomicInteger();

	private final AtomicLong						sequenceCounter	= new AtomicLong();

	private final ConcurrentHashMap<Key, Long>		keyToAccess		= new ConcurrentHashMap<>();

	private final ConcurrentNavigableMap<Long, Key>	accessToKey		= new ConcurrentSkipListMap<>();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void added(Key key) {
		keyToAccess.compute(key, (k, s) -> {
			if ( s != null )
				return s;

			entryCount.incrementAndGet();
			long seq = sequenceCounter.incrementAndGet();
			accessToKey.put(seq, k);
			return seq;
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void accessed(Key key) {
		keyToAccess.compute(key, (k, oldSeq) -> {
			if ( oldSeq == null )
				return null;
			long newSeq = sequenceCounter.incrementAndGet();
			accessToKey.remove(oldSeq);
			accessToKey.put(newSeq, k);
			return newSeq;
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getKeyCount() {
		return entryCount.get();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Key> iteratePotentialVictims() {
		return new Iterator<>() {

			final Iterator<Entry<Long, Key>> src = accessToKey.entrySet().iterator();

			Key lastKey;

			@Override
			public boolean hasNext() {
				return src.hasNext();
			}

			@Override
			public Key next() {
				lastKey = src.next().getValue();
				return lastKey;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public void remove() {
				keyToAccess.compute(lastKey, (key, seq) -> {
					src.remove();
					entryCount.decrementAndGet();
					return null;
				});
			}

		};
	}

}
