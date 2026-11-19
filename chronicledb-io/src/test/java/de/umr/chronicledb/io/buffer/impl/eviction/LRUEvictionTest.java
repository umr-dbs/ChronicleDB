package de.umr.chronicledb.io.buffer.impl.eviction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.io.buffer.EvictionStrategy;

/**
 * 
 */
public class LRUEvictionTest {

	protected EvictionStrategy<Long> getStrategy() {
		return new LRUEviction<>();
	}

	@Test
	public void testEmpty() {
		var s = getStrategy();
		Assert.assertEquals(0, s.getKeyCount());
		Assert.assertFalse(s.iteratePotentialVictims().hasNext());
	}

	@Test
	public void testAdd() {
		var s = getStrategy();

		List<Long> keys = Arrays.asList(1L, 2L, 3L, 4L, 5L);

		for (Long key : keys)
			s.added(key);

		Assert.assertEquals(keys.size(), s.getKeyCount());

		List<Long> cmp = new ArrayList<>();
		s.iteratePotentialVictims().forEachRemaining(cmp::add);

		Assert.assertEquals(keys, cmp);
	}

	@Test
	public void testAddDuplicateKey() {
		var s = getStrategy();
		s.added(42L);
		s.added(42L);

		Assert.assertEquals(1, s.getKeyCount());

		List<Long> cmp = new ArrayList<>();
		s.iteratePotentialVictims().forEachRemaining(cmp::add);

		Assert.assertEquals(Collections.singletonList(42L), cmp);

	}

	@Test
	public void testAddWithAccess() {
		var s = getStrategy();

		List<Long> keys = new ArrayList<>(Arrays.asList(1L, 2L, 3L, 4L, 5L));

		for (Long key : keys)
			s.added(key);

		s.accessed(3L);

		Assert.assertEquals(keys.size(), s.getKeyCount());

		keys.add(keys.remove(2));

		List<Long> cmp = new ArrayList<>();
		s.iteratePotentialVictims().forEachRemaining(cmp::add);

		Assert.assertEquals(keys, cmp);
	}

	@Test
	public void testAccessUnknownKey() {
		var s = getStrategy();

		List<Long> keys = Arrays.asList(1L, 2L, 3L, 4L, 5L);

		for (Long key : keys)
			s.added(key);

		s.accessed(42L);

		Assert.assertEquals(keys.size(), s.getKeyCount());

		List<Long> cmp = new ArrayList<>();
		s.iteratePotentialVictims().forEachRemaining(cmp::add);

		Assert.assertEquals(keys, cmp);
	}

	@Test
	public void testRemoveFirst() {
		var s = getStrategy();

		List<Long> keys = Arrays.asList(1L, 2L, 3L, 4L, 5L);

		for (Long key : keys)
			s.added(key);

		Assert.assertEquals(keys.size(), s.getKeyCount());

		List<Long> cmp = new ArrayList<>();

		var vIter = s.iteratePotentialVictims();
		vIter.next();
		vIter.remove();

		s.iteratePotentialVictims().forEachRemaining(cmp::add);
		Assert.assertEquals(keys.size()-1, s.getKeyCount());
		Assert.assertEquals(keys.subList(1, keys.size()), cmp);
	}

	@Test
	public void testRemoveWithin() {
		var s = getStrategy();

		List<Long> keys = new ArrayList<>(Arrays.asList(1L, 2L, 3L, 4L, 5L));

		for (Long key : keys)
			s.added(key);

		Assert.assertEquals(keys.size(), s.getKeyCount());

		List<Long> cmp = new ArrayList<>();

		var vIter = s.iteratePotentialVictims();
		vIter.next();
		vIter.next();
		vIter.remove();

		keys.remove(1);

		s.iteratePotentialVictims().forEachRemaining(cmp::add);
		Assert.assertEquals(keys.size(), s.getKeyCount());
		Assert.assertEquals(keys, cmp);
	}

}
