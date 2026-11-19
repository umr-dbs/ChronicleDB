package de.umr.chronicledb.index.tabplus.pages;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import de.umr.chronicledb.common.util.KeyValue;
import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.Square;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.io.raw.Block;

/**
 * 
 */
public class IndexPageTest extends AbstractTABPlusPageTest {

	protected IndexPage<Long, Square> createPage(float spare) {
		return createPage(1, spare);
	}

	protected IndexPage<Long, Square> createPage(int level, float spare) {
		assert level > TABPlusPage.LEAF_LEVEL;
		return TABPlusPage.create(config, level, spare).asIndex();
	}

	@Test
	public void testEmpty() {
		var page = createPage(1, spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertFalse(page.getFirstChild(desc).isPresent());
		Assert.assertFalse(page.getMaxKey(desc).isPresent());
		Assert.assertFalse(page.computeAggregates(desc).isPresent());

		testLoadAndCopy(page);
	}

	@Test
	public void testSingleEntry() {
		var page = createPage(1, spare);

		var ie = createIndexEntry(5);
		page.append(ie, desc);

		Assert.assertFalse(page.isEmpty());
		Assert.assertFalse(page.isFull(desc));

		validateIndexEntry(ie.getKey(), page.findFirst(5L, desc));
		validateIndexEntry(ie.getKey(), page.findFirstWithIndex(5L, desc).map(KeyValue::getValue));
		Assert.assertEquals(0, page.findFirstWithIndex(5L, desc).map(KeyValue::getKey).orElseThrow().intValue());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(ie.getKey(), page.getMaxKey(desc).get());

		Assert.assertTrue(page.computeAggregates(desc).isPresent());
		Assert.assertEquals(ie.getAggregates().getAggregationValue(agg),
			page.computeAggregates(desc).map(sma -> sma.getAggregationValue(agg).get()));

		testLoadAndCopy(page);
	}

	@Test
	public void testTwoEntries() {
		var page = createPage(1, spare);

		var ie1 = createIndexEntry(5);
		var ie2 = createIndexEntry(10);

		page.append(ie1, desc);
		page.append(ie2, desc);

		validateIndexEntry(ie1.getKey(), page.findFirst(ie1.getKey(), desc));
		validateIndexEntry(ie1.getKey(), page.findFirstWithIndex(ie1.getKey(), desc).map(KeyValue::getValue));

		validateIndexEntry(ie2.getKey(), page.findFirst(ie2.getKey(), desc));
		validateIndexEntry(ie2.getKey(), page.findFirstWithIndex(ie2.getKey(), desc).map(KeyValue::getValue));

		Assert.assertFalse(page.isEmpty());
		Assert.assertFalse(page.isFull(desc));

		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(ie1, page.getFirstChild(desc).get());

		Assert.assertTrue(page.getLastChild(desc).isPresent());
		Assert.assertEquals(ie2, page.getLastChild(desc).get());

		Assert.assertEquals(1, page.getLastChildWithIndex(desc).map(KeyValue::getKey).orElseThrow().intValue());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(ie2.getKey(), page.getMaxKey(desc).get());

		Assert.assertTrue(page.computeAggregates(desc).isPresent());
		Assert.assertEquals(ie1.getAggregates().merge(ie2.getAggregates()).getAggregationValue(agg),
			page.computeAggregates(desc).map(sma -> sma.getAggregationValue(agg).get()));

		testLoadAndCopy(page);
	}

	@Test
	public void testFullNode() {
		var page = createPage(1, spare);

		final int numEntries = page.getEntriesLeft(desc);

		for (long i = 0; i < numEntries; i++) {
			var chk = page.append(createIndexEntry(i), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(i, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertTrue(page.isFull(desc));
		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(createIndexEntry(0), page.getFirstChild(desc).get());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(createIndexEntry(numEntries - 1).getKey(), page.getMaxKey(desc).get());

		for (long i = 0; i < numEntries; i++) {
			var r = page.findFirst(i, desc);
			validateIndexEntry(i, r);
		}

		testLoadAndCopy(page);
	}

	@Test
	public void testOverflow() {
		var page = createPage(1, spare);

		final int numEntries = page.getEntriesLeft(desc);

		for (long i = 0; i < numEntries; i++) {
			var chk = page.append(createIndexEntry(i), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(i, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertTrue(page.isFull(desc));
		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(createIndexEntry(0), page.getFirstChild(desc).get());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(createIndexEntry(numEntries - 1).getKey(), page.getMaxKey(desc).get());

		{
			Assert.assertFalse(page.append(createIndexEntry(numEntries), desc).isPresent());
		}

		for (long i = 0; i < numEntries; i++) {
			var r = page.findFirst(i, desc);
			validateIndexEntry(i, r);
		}

		testLoadAndCopy(page);
	}

	@Test
	public void testInsertInOrder() {
		var page = createPage(spare);

		final int numEntries = page.getEntriesLeft(desc);
		;

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (long i = 0; i < numEntries; i++) {
			var chk = page.insert(createIndexEntry(i), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(i, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(numEntries, page.getEntryCount());

		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(createIndexEntry(0), page.getFirstChild(desc).get());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(createIndexEntry(numEntries - 1).getKey(), page.getMaxKey(desc).get());

		for (long i = 0; i < numEntries; i++) {
			var r = page.findFirst(i, desc);
			validateIndexEntry(i, r);
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testInsertOutOfOrder() {
		var page = createPage(spare);

		final int numEntries = page.getEntriesLeft(desc);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < numEntries; i++) {
			if ( i == 3 || i == 6 )
				continue;
			var chk = page.insert(createIndexEntry(i), desc);
			Assert.assertTrue(chk.isPresent());
		}

		// Insert 3
		{
			var chk = page.insert(createIndexEntry(3), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(3, chk.getAsInt());
		}

		// Insert 6
		{
			var chk = page.insert(createIndexEntry(6), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(6, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(numEntries, page.getEntryCount());

		for (long i = 0; i < numEntries; i++) {
			var r = page.findFirst(i, desc);
			validateIndexEntry(i, r);
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testInsertOverflow() {
		var page = createPage(spare);
		final int numEntries = page.getEntriesLeft(desc);
		;

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (long i = 0; i < numEntries; i++) {
			var chk = page.insert(createIndexEntry(i), desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(i, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(numEntries, page.getEntryCount());

		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(createIndexEntry(0), page.getFirstChild(desc).get());

		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(createIndexEntry(numEntries - 1).getKey(), page.getMaxKey(desc).get());

		var ir = page.insert(createIndexEntry(numEntries), desc);
		Assert.assertFalse(ir.isPresent());

		for (long i = 0; i < numEntries; i++) {
			var r = page.findFirst(i, desc);
			validateIndexEntry(i, r);
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testFind() {
		var page = createPage(1, spare);

		final int numEntries = page.getEntriesLeft(desc);

		for (long idx = 0; idx < numEntries; idx++) {
			IndexEntry<Long, Square> ie = createIndexEntry(idx*2);

			var chk = page.append(ie, desc);
			Assert.assertTrue(chk.isPresent());
			Assert.assertEquals(idx, chk.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertTrue(page.isFull(desc));
		Assert.assertTrue(page.getFirstChild(desc).isPresent());
		Assert.assertEquals(0L, page.getFirstChild(desc).get().getChildId());

		testLoadAndCopy(page);

		{
			var res = page.findFirst(4L, desc);
			Assert.assertTrue(res.isPresent());
			Assert.assertEquals(4L, res.get().getKey().longValue());

		}

		{
			var res = page.findFirst(3L, desc);
			Assert.assertTrue(res.isPresent());
			Assert.assertEquals(4L, res.get().getKey().longValue());

		}

		{
			var res = page.findFirst(-42L, desc);
			Assert.assertTrue(res.isPresent());
			Assert.assertEquals(0L, res.get().getKey().longValue());

		}

		{
			var res = page.findFirst(1024L, desc);
			Assert.assertFalse(res.isPresent());
		}
	}

	@Test(expected = IllegalStateException.class)
	public void testSplitEmpty() {
		createPage(spare).split(config);
	}

	@Test
	public void testSplitSingleEntry() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		page.append(createIndexEntry(0), desc);

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(1, page.getEntryCount());

		var sr = page.split(config);

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(1, page.getEntryCount());

		Assert.assertTrue(sr.getNewPage().isEmpty());

		Assert.assertEquals(0L, sr.getSeparator().longValue());
	}

	@Test
	public void testSplitFull() {
		var page = createPage(spare);

		final int numEntries = page.getEntriesLeft(desc);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < numEntries; i++) {
			var ir = page.insert(createIndexEntry(i), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(i, ir.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(numEntries, page.getEntryCount());

		var sr = page.split(config);

		Assert.assertFalse(page.isEmpty());
		Assert.assertTrue(page.getEntryCount() < numEntries);

		Assert.assertFalse(sr.getNewPage().isEmpty());
		Assert.assertTrue(sr.getNewPage().getEntryCount() < numEntries);

		List<IndexEntry<Long, Square>> all = new ArrayList<>();

		for (var ei = page.iterateEntries(desc); ei.hasNext();) {
			all.add(ei.next());
		}

		Assert.assertEquals(all.get(all.size() - 1).getKey(), sr.getSeparator());

		for (var ei = sr.getNewPage().asIndex().iterateEntries(desc); ei.hasNext();) {
			all.add(ei.next());
		}

		Assert.assertEquals(numEntries, all.size());

		for (int i = 1; i < all.size(); i++) {
			Assert.assertTrue(all.get(i - 1).getKey() < all.get(i).getKey());
		}
	}

	private IndexEntry<Long, Square> createIndexEntry(long key) {
		AggregationValues<Square> avs =
			AggregationValues.create(List.of(agg), Collections.singleton(new Square(key*3)).iterator());
		return new IndexEntry<Long, Square>(key, key * 2, avs);
	}

	private void validateIndexEntry(long key, Optional<IndexEntry<Long, Square>> r) {
		Assert.assertTrue(r.isPresent());
		Assert.assertEquals(key, r.get().getKey().longValue());
		Assert.assertEquals(key * 2, r.get().getChildId());
		Assert.assertEquals(key * 3, r.get().getAggregates().getAggregationValue(agg).get().longValue());
	}

	private void testLoadAndCopy(IndexPage<Long, Square> page) {
		Block src = page.getBlock();
		Block dup = config.getBlockFactory().create(src.getSize());
		dup.getBytes().put(src.getBytes());
		var loaded = TABPlusPage.load(config, dup).asIndex();
		comparePages(page, loaded);

		comparePages(page, page.copy(config.getBlockFactory()));

	}

	private void comparePages(IndexPage<Long, Square> p1, IndexPage<Long, Square> p2) {
		Assert.assertEquals(p1.isEmpty(), p2.isEmpty());
		Assert.assertEquals(p1.getEntryCount(), p2.getEntryCount());

		Iterator<IndexEntry<Long, Square>> i1 = p1.iterateEntries(desc);
		Iterator<IndexEntry<Long, Square>> i2 = p2.iterateEntries(desc);

		while (i1.hasNext() && i2.hasNext()) {
			Assert.assertEquals(i1.next(), i2.next());
		}
	}

}
