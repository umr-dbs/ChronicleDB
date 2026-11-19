package de.umr.chronicledb.index.tabplus.pages;

import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.Square;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.SquareSerializer;
import de.umr.chronicledb.io.raw.Block;

/**
 * 
 */
public class LeafPageTest extends AbstractTABPlusPageTest {

	protected LeafPage<Long, Square> createPage(float spare) {
		return TABPlusPage.create(config, TABPlusPage.LEAF_LEVEL, spare).asLeaf();
	}

	@Test(expected = AssertionError.class)
	public void testGetNegativeIndex() {
		var page = createPage(spare);
		page.getEntry(-1);
	}

	@Test
	public void testGetNotPresent() {
		var page = createPage(spare);
		Assert.assertFalse(page.getEntry(0).isPresent());
	}

	@Test
	public void testGetMaxKeyNotPresent() {
		var page = createPage(spare);
		Assert.assertFalse(page.getMaxKey(desc).isPresent());
	}

	@Test
	public void testGetMaxKey() {
		var page = createPage(spare);
		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}
		Assert.assertTrue(page.getMaxKey(desc).isPresent());
		Assert.assertEquals(9L, page.getMaxKey(desc).get().longValue());
	}

	@Test
	public void testCopy() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		var cpy = page.copy(config.getBlockFactory());

		comparePages(page, cpy);
	}

	@Test
	public void testAppendSingleOK() {
		var page = createPage(spare);
		Square s1 = new Square(2);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		page.append(s1, desc);

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(1, page.getEntryCount());

		var chk = page.getEntry(0);

		Assert.assertTrue(chk.isPresent());
		Assert.assertEquals(s1, chk.get());

		testLoadAndCopy(page);
	}

	@Test
	public void testAppendMultipleOK() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(10, page.getEntryCount());

		for (int i = 0; i < 10; i++) {
			Assert.assertEquals(new Square(i), page.getEntry(i).get());
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testComputeAggregateEmpty() {
		var page = createPage(spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());
		Assert.assertFalse(page.computeAggregates(desc).isPresent());
		testLoadAndCopy(page);
	}

	@Test
	public void testComputeAggregate() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());
		Assert.assertFalse(page.computeAggregates(desc).isPresent());

		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(10, page.getEntryCount());
		Assert.assertTrue(page.computeAggregates(desc).isPresent());

		Assert.assertEquals(45L,
			page.computeAggregates(desc).map(avs -> avs.getAggregationValue(agg).get()).get().longValue());
	}

	@Test
	public void testGetAggregateEmpty() {
		var page = createPage(spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		final Range<Long> keyRange = new Range<>(0L, 100L, true, false);
		var avs = page.getAggregates(keyRange, desc);
		Assert.assertFalse(avs.getAggregationValue(agg).isPresent());
	}

	@Test
	public void testGetAggregateFullRange() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());
		Assert.assertFalse(page.computeAggregates(desc).isPresent());

		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(10, page.getEntryCount());

		final Range<Long> keyRange = new Range<>(0L, 100L, true, false);
		var avs = page.getAggregates(keyRange, desc);
		Assert.assertTrue(page.getAggregates(keyRange, desc).getAggregationValue(agg).isPresent());

		Assert.assertEquals(45L, avs.getAggregationValue(agg).get().longValue());
	}

	@Test
	public void testGetAggregatePartialRange() {
		var page = createPage(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());
		Assert.assertFalse(page.computeAggregates(desc).isPresent());

		for (int i = 0; i < 10; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(10, page.getEntryCount());

		final Range<Long> keyRange = new Range<>(4L, 9L, true, false);
		var avs = page.getAggregates(keyRange, desc);
		Assert.assertTrue(page.getAggregates(keyRange, desc).getAggregationValue(agg).isPresent());

		Assert.assertEquals(30L, avs.getAggregationValue(agg).get().longValue());
	}

	@Test
	public void testAppendOverflowOK() {
		var page = createPage(spare);

		final int squaresPerLeaf = getSquaresPerLeaf(spare);

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < squaresPerLeaf; i++) {
			Assert.assertTrue(page.append(new Square(i), desc).isPresent());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(squaresPerLeaf, page.getEntryCount());

		for (int i = 0; i < squaresPerLeaf; i++) {
			Assert.assertEquals(new Square(i), page.getEntry(i).get());
		}

		Assert.assertFalse(page.append(new Square(squaresPerLeaf), desc).isPresent());

		testLoadAndCopy(page);
	}

	@Test
	public void testInsertInOrder() {
		var page = createPage(spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < 5; i++) {
			var ir = page.insert(new Square(i), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(i, ir.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(5, page.getEntryCount());

		for (int i = 0; i < 5; i++) {
			Assert.assertEquals(new Square(i), page.getEntry(i).get());
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testInsertOutOfOrder() {
		var page = createPage(spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		for (int i = 0; i < 10; i++) {
			if ( i == 3 || i == 6 )
				continue;
			var ir = page.insert(new Square(i), desc);
			Assert.assertTrue(ir.isPresent());
		}

		// Insert 3
		{
			var ir = page.insert(new Square(3), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(3, ir.getAsInt());
		}

		// Insert 6
		{
			var ir = page.insert(new Square(6), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(6, ir.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(10, page.getEntryCount());

		for (int i = 0; i < 10; i++) {
			Assert.assertEquals(new Square(i), page.getEntry(i).get());
		}
		testLoadAndCopy(page);
	}

	@Test
	public void testInsertOverflow() {
		var page = createPage(spare);
		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		final int squaresPerLeaf = getSquaresPerLeaf(spare);

		for (int i = 0; i < squaresPerLeaf; i++) {
			var ir = page.insert(new Square(i), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(i, ir.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(squaresPerLeaf, page.getEntryCount());

		var ir = page.insert(new Square(squaresPerLeaf), desc);
		Assert.assertFalse(ir.isPresent());

		for (int i = 0; i < squaresPerLeaf; i++) {
			Assert.assertEquals(new Square(i), page.getEntry(i).get());
		}
		testLoadAndCopy(page);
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

		page.append(new Square(0), desc);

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

		Assert.assertTrue(page.isEmpty());
		Assert.assertEquals(0, page.getEntryCount());

		final int squaresPerLeaf = getSquaresPerLeaf(spare);

		for (int i = 0; i < squaresPerLeaf; i++) {
			var ir = page.insert(new Square(i), desc);
			Assert.assertTrue(ir.isPresent());
			Assert.assertEquals(i, ir.getAsInt());
		}

		Assert.assertFalse(page.isEmpty());
		Assert.assertEquals(squaresPerLeaf, page.getEntryCount());

		var sr = page.split(config);

		Assert.assertFalse(page.isEmpty());
		Assert.assertTrue(page.getEntryCount() < squaresPerLeaf);

		Assert.assertFalse(sr.getNewPage().isEmpty());
		Assert.assertTrue(sr.getNewPage().getEntryCount() < squaresPerLeaf);

		List<Square> all = new ArrayList<>();

		for (int i = 0; i < page.getEntryCount(); i++) {
			all.add(page.getEntry(i).get());
		}

		Assert.assertEquals(all.get(all.size() - 1).value, sr.getSeparator().longValue());

		for (int i = 0; i < sr.getNewPage().getEntryCount(); i++) {
			all.add(sr.getNewPage().asLeaf().getEntry(i).get());
		}

		Assert.assertEquals(squaresPerLeaf, all.size());

		for (int i = 1; i < all.size(); i++) {
			Assert.assertTrue(all.get(i - 1).value < all.get(i).value);
		}
	}

	private void testLoadAndCopy(LeafPage<Long, Square> page) {
		Block src = page.getBlock();
		Block dup = config.getBlockFactory().create(src.getSize());
		dup.getBytes().put(src.getBytes());
		var loaded = TABPlusPage.load(config, dup).asLeaf();
		comparePages(page, loaded);

		comparePages(page, page.copy(config.getBlockFactory()));
	}

	private void comparePages(LeafPage<Long, Square> p1, LeafPage<Long, Square> p2) {
		Assert.assertEquals(p1.isEmpty(), p2.isEmpty());
		Assert.assertEquals(p1.getEntryCount(), p2.getEntryCount());

		for (int i = 0; i < p1.getEntryCount(); i++) {
			Assert.assertEquals(p1.getEntry(i), p2.getEntry(i));
		}

	}

	private int getSquaresPerLeaf(float spare) {
		return (int) (pageSize * (1f - spare) - TABPlusPage.OFFSET_DATA_START) /
			new SquareSerializer().getSerializedSize();
	}

}
