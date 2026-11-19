package de.umr.chronicledb.index.tabplus.pages;

import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.Square;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.SquareSerializer;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.index.util.TestUtil;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;

/**
 * 
 */
public abstract class AbstractTABPlusPageTest {

	protected final Path										dir			= TestUtil.TEST_ROOT_DIR
		.resolve("tabPlusTree");

	protected final String										name		= "test";

	protected final Aggregate<Square, Long, Long>				agg			= new Aggregate<>() {

		@Override
		public String getId() {
			return "SUM";
		}

		@Override
		public Long lift(Square in) {
			return in.value;
		}

		@Override
		public Long merge(Long left, Long right) {
			return left+right;
		}

		@Override
		public Long lower(Long in) {
			return in;
		}
		
	};

	protected final PersistentAggregate<Square, Long, Long>		pAgg		=
		new PersistentAggregate<>(agg, LongSerializer.INSTANCE);

	protected final int											pageSize	= 256;

	protected final float										spare		= 0.1f;

	protected final TABPlusIndexValueDescription<Long, Square>	desc		=
		new TABPlusIndexValueDescription<>(sq -> sq.value, new LongSerializer(),
			new SquareSerializer(),
			new AggregationConfig<>(List.of(pAgg)),
			bb -> bb.getLong(bb.position()));
	

	protected final TABPlusConfig<Long, Square>					config		= new TABPlusConfig<>(
		desc,
		dir,
		name,
		new ByteBufferBlockFactory(false, ByteOrder.nativeOrder()),
		pageSize,
		100,
		spare);

	protected abstract TABPlusPage<Long, Square> createPage(float spare);

	@Test
	public void testPointer() {
		var page = createPage(spare);

		Assert.assertFalse(page.getPrev().isPresent());
		Assert.assertFalse(page.getNext().isPresent());

		validateCopy(page);
		validateLoad(page);

		page.setPrev(OptionalLong.of(42));
		page.setNext(OptionalLong.of(1337));

		Assert.assertTrue(page.getPrev().isPresent());
		Assert.assertEquals(42L, page.getPrev().getAsLong());
		Assert.assertTrue(page.getNext().isPresent());
		Assert.assertEquals(1337L, page.getNext().getAsLong());

		validateCopy(page);
		validateLoad(page);

		page.setNext(OptionalLong.empty());
		page.setPrev(OptionalLong.empty());

		Assert.assertFalse(page.getPrev().isPresent());
		Assert.assertFalse(page.getNext().isPresent());

		validateCopy(page);
		validateLoad(page);

	}

	private void validateCopy(TABPlusPage<Long, Square> p1) {
		validatePages(p1, p1.copy(config.getBlockFactory()));
	}

	private void validateLoad(TABPlusPage<Long, Square> p1) {
		Block src = p1.getBlock();
		Block dup = config.getBlockFactory().create(src.getSize());
		dup.getBytes().put(src.getBytes());
		validatePages(p1, TABPlusPage.load(config, dup));
	}

	private void validatePages(TABPlusPage<Long, Square> p1, TABPlusPage<Long, Square> p2) {
		Assert.assertEquals(p1.getPrev(), p2.getPrev());
		Assert.assertEquals(p1.getNext(), p2.getNext());
		Assert.assertEquals(p1.getLevel(), p2.getLevel());
	}
}
