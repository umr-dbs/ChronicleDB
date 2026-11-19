package de.umr.chronicledb.event.store.tabPlus.base;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;
import de.umr.chronicledb.event.store.event.*;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationOptimizer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeCount;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeSum;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.ApplicationTimeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.ApplicationTimeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.EventCount;
import de.umr.chronicledb.event.store.config.BufferConfigPojo;
import de.umr.chronicledb.event.store.config.ContainerConfigPojo;
import de.umr.chronicledb.event.store.config.SecondaryIndexConfigPojo;
import de.umr.chronicledb.event.util.TestUtil;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.event.Event;
import de.umr.event.ex.EPException;
import de.umr.event.impl.SimpleEvent;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import de.umr.event.schema.EventSchema;
import de.umr.event.schema.IncompatibleTypeException;
import de.umr.event.schema.SchemaException;
import de.umr.expressions.definition.logical.True;
import de.umr.jepc.v2.api.bridge.EventChannel;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.api.epa.UserDefinedEPA;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Predicate;


/**
 * 
 */

@RunWith(Parameterized.class)
public abstract class AbstractTABPlusEventStoreTest<T extends AbstractTABPlusTree<Long, SystemTimeEvent>> {

	@Parameterized.Parameters(name = "orderedOOOMerge={0}")
	public static Collection<Object[]> data() {
		return Arrays.asList(new Object[][] {
				{ false }
				,
				{ true }
		});
	}

	private static final Path				dir			= TestUtil.TEST_ROOT_DIR.resolve("tabPlus");

	private static final String				name		= "test";

	private static final int				blockSize	= 8192;

	private static final float				spare		= 0.1f;

	private static final int				bufferSize	= 100;

	private static final int 				outOfOrderSize = 200;

	private final int eventsPerLeaf;

	private final EventSchema schema;

	private final EventAggregationConfig materializedAggregates;

	private final TABPlusConfig<SystemTimeKey,SystemTimeEvent> tabConfig;

	/**
	 * Creates a new EventTABPlusTreeTest instance
	 */
	public AbstractTABPlusEventStoreTest(boolean orderedOOOMerge) {
		schema = new EventSchema(
				new Attribute("inc", DataType.LONG),
				new Attribute("dec", DataType.LONG));

		materializedAggregates = EventAggregationConfig.create()
				.addAggregate(new EventCount())
				.addAggregate(new AttributeCount("inc"))
				.addAggregate(new AttributeSum("inc"))
				.addAggregate(new AttributeMin("inc"))
				.addAggregate(new AttributeMax("inc"))
				.addAggregate(new AttributeCount("dec"))
				.addAggregate(new AttributeSum("dec"))
				.addAggregate(new AttributeMin("dec"))
				.addAggregate(new AttributeMax("dec"));


		final BlockFactory blockFactory = new ByteBufferBlockFactory(false,ByteOrder.nativeOrder());

		tabConfig = new TABPlusConfig<>(
				new TABPlusIndexValueDescription<>(
						SystemTimeKey::new,
						SystemTimeKeySerializer.INSTANCE,
						SystemTimeEventSerializer.create(schema),
						materializedAggregates.createAggregationConfig(schema),
						SystemTimeEventSerializer::extractKey),
				dir,
				name,
				blockFactory,
				blockSize,
				bufferSize,
				spare
		);


		LeafPage<SystemTimeKey,SystemTimeEvent> p = TABPlusPage.create(tabConfig,0,spare).asLeaf();
		var e = new SystemTimeWrapper(createDefaultEvent(1,1),1L);
		while (	p.append(e, tabConfig.getValueDescription()).isPresent() );

		this.eventsPerLeaf = p.getEntryCount();
	}

	private AbstractTABPlusEventStore createTree(TABPlusConfig<SystemTimeKey,SystemTimeEvent> config,
												    int oooSize,
												    EventSchema schema,
												    EventAggregationConfig aggregationConfig) throws IOException {
		return createTree(config,List.of(),oooSize,schema,aggregationConfig);
	}


	protected abstract AbstractTABPlusEventStore createTree(
			TABPlusConfig<SystemTimeKey,SystemTimeEvent> config,
			List<SecondaryIndexConfigPojo> secondaryIndexes,
			int oooSize,
			EventSchema schema,
			EventAggregationConfig aggregationConfig) throws IOException;

	@Before
	public void setUp() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	@After
	public void tearDown() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	@Test
	public void testClose() throws IOException {
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			Assert.assertTrue(tree.isOpen());
			tree.close();
			Assert.assertFalse(tree.isOpen());
			tree.close();
			Assert.assertFalse(tree.isOpen());
		}
	}

	@Test
	public void testGetKeyRange() throws IOException {
		final int eventCount = 100_000;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			var kr = tree.getKeyRange();
			Assert.assertFalse(kr.isPresent());
			tree.insert(createDefaultEvent(0, eventCount));
			kr = tree.getKeyRange();
			Assert.assertTrue(kr.isPresent());
			Assert.assertEquals(0L, kr.get().getLower().longValue());
			Assert.assertEquals(0L, kr.get().getUpper().longValue());
			Assert.assertTrue(kr.get().isLowerInclusive());
			Assert.assertTrue(kr.get().isUpperInclusive());

			for (int i = 1; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			kr = tree.getKeyRange();
			Assert.assertTrue(kr.isPresent());
			Assert.assertEquals(0L, kr.get().getLower().longValue());
			Assert.assertEquals(eventCount - 1, kr.get().getUpper().longValue());
			Assert.assertTrue(kr.get().isLowerInclusive());
			Assert.assertTrue(kr.get().isUpperInclusive());
		}
	}

	@Test
	public void testAggregates() throws IOException {
		final int eventCount = 100_000;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			// Test aggregates

			long aggregatedCount = tree.getAggregate(new EventCount(), Long.class).orElseThrow();
			Assert.assertEquals(eventCount, aggregatedCount);

			long applicationtimeMin = tree.getAggregate(new ApplicationTimeMin(), Long.class).orElseThrow();
			long applicationtimeMax = tree.getAggregate(new ApplicationTimeMax(), Long.class).orElseThrow();

			Assert.assertEquals(0L, applicationtimeMin);
			Assert.assertEquals(99999L, applicationtimeMax);

			Range<Long> kr = new Range<>(1024L, 2048L, true, false);

			{
				long min = tree.getAggregate(new AttributeMin("inc"), kr, Long.class).orElseThrow();
				long max = tree.getAggregate(new AttributeMax("inc"), kr, Long.class).orElseThrow();

				Assert.assertEquals(1024L, min);
				Assert.assertEquals(2047L, max);

				applicationtimeMin = tree.getAggregate(new ApplicationTimeMin(),kr, Long.class).orElseThrow();
				applicationtimeMax = tree.getAggregate(new ApplicationTimeMax(),kr, Long.class).orElseThrow();

				Assert.assertEquals(1024L, applicationtimeMin);
				Assert.assertEquals(2047L, applicationtimeMax);
			}

			{
				long min = tree.getAggregate(new AttributeMin("dec"), kr, Long.class).orElseThrow();
				long max = tree.getAggregate(new AttributeMax("dec"), kr, Long.class).orElseThrow();

				Assert.assertEquals(eventCount - 2048L, min);
				Assert.assertEquals(eventCount - 1025L, max);
			}

		}
	}

	@Test
	public void testScan() throws IOException {
		final int eventCount = 100_000;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			try (var c = tree.scan().open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(count, e.getT1());
					Assert.assertEquals(count, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1, e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(eventCount, count);
			}

			Range<Long> kr = new Range<>(1024L, 2048L, true, false);

			try (var c = tree.scan(kr).open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(kr.getLower() + count, e.getT1());
					Assert.assertEquals(kr.getLower() + count, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1 - kr.getLower(), e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(1024, count);
			}
		}
	}

	@Test
	public void testFilter() throws IOException {
		final int eventCount = 100_000;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			try (var c = tree.filter(e -> (e.get(0, Long.class) >= 1024L && e.get(0, Long.class) < 2048L)).open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(count + 1024, e.getT1());
					Assert.assertEquals(count + 1024, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1 - 1024, e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(1024, count);
			}

			Range<Long> kr = new Range<>(1024L, 1536L, true, false);

			try (var c = tree.filter(kr, e -> (e.get(0, Long.class) >= 1024L && e.get(0, Long.class) < 2048L)).open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(count + 1024, e.getT1());
					Assert.assertEquals(count + 1024, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1 - 1024, e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(512, count);
			}
		}
	}

	@Test
	public void testAggregateFilter() throws IOException {
		final int eventCount = 100_000;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			Predicate<Event> ep = e -> (e.get(0, Long.class) >= 1024L && e.get(0, Long.class) < 2048L);

			final AttributeMin al = new AttributeMin("inc");
			final AttributeMax au = new AttributeMax("inc");

			Predicate<EventAggregationValues> ap =
				eav -> eav.getAggregationValue(al).map(x -> ((Long) x) < 2048L).orElse(false) &&
					eav.getAggregationValue(au).map(x -> ((Long) x) >= 1024L).orElse(false);

			try (var c = tree.filter(ep, ap).open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(count + 1024, e.getT1());
					Assert.assertEquals(count + 1024, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1 - 1024, e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(1024, count);
			}

			Range<Long> kr = new Range<>(1024L, 1536L, true, false);

			try (var c = tree.filter(kr, ep, ap).open()) {
				long count = 0;
				while (c.hasNext()) {
					Event e = c.next();
					Assert.assertEquals(count + 1024, e.getT1());
					Assert.assertEquals(count + 1024, e.get(0, Long.class).longValue());
					Assert.assertEquals(eventCount - count - 1 - 1024, e.get(1, Long.class).longValue());
					count++;
				}
				Assert.assertEquals(512, count);
			}
		}
	}
	
	@Test
	public void testAggregateRewrites() throws IOException {
		final int eventCount = 100_000;
		
		final EventAggregate agg = new AttributeCount("inc");
		
		EventAggregationOptimizer optimizer = new EventAggregationOptimizer(schema, materializedAggregates.getAggregates());
		Assert.assertTrue( optimizer.getDefinedAggregates().contains(agg) );
		Assert.assertFalse( optimizer.getOptimizedAggregates().contains(agg) );
		
		
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));
			
			Optional<Long> res = tree.getAggregate(agg, Long.class);
			
			Assert.assertTrue(res.isPresent());
			Assert.assertEquals(eventCount, res.get().intValue());
		}
	}

	////////////////////////////// SECONDARY INDEXING /////////////////////////////////

	@Test
	public void testSecondaryIndexingBasic() throws IOException {
		final int eventCount = 100_000;

		Attribute a1 = schema.byName("INC");
		Attribute a2 = schema.byName("DEC");

		SecondaryIndexConfigPojo c1 = new SecondaryIndexConfigPojo(a1.getName(), SecondaryIndexConfigPojo.Type.BPLUS,
				new ContainerConfigPojo(ContainerConfigPojo.ContainerType.BLOCK_FILE, blockSize,false,false),
				new BufferConfigPojo(BufferConfigPojo.BufferType.MAP, BufferConfigPojo.EvictionType.LRU,bufferSize) );

		SecondaryIndexConfigPojo c2 = new SecondaryIndexConfigPojo(a2.getName(), SecondaryIndexConfigPojo.Type.BPLUS,
				new ContainerConfigPojo(ContainerConfigPojo.ContainerType.BLOCK_FILE, blockSize,false,false),
				new BufferConfigPojo(BufferConfigPojo.BufferType.MAP, BufferConfigPojo.EvictionType.LRU,bufferSize) );


		try ( var store = createTree(tabConfig, List.of(c1,c2),outOfOrderSize,schema,materializedAggregates) ) {
			var incIdx = store.getComponents().getSecondaryIndex(a1.getName(),Long.class).orElseThrow();
			var decIdx = store.getComponents().getSecondaryIndex(a2.getName(),Long.class).orElseThrow();


			for (int i = 0; i < eventCount; i++)
				store.insert(createDefaultEvent(i, eventCount));

			try ( var c = incIdx.scan().open() ) {
				int count = 0;
				while ( c.hasNext() ) {
					var sie = c.next();
					var pi = store.primaryIndex.get(sie.getTid());
					Assert.assertEquals(sie.getKey(), pi.orElseThrow().get(0,Long.class));
					Assert.assertEquals(sie.getTimestamp(), pi.orElseThrow().getT1());
					count++;
				}
				Assert.assertEquals(eventCount,count);
			}

			try ( var c = decIdx.scan().open() ) {
				int count = 0;
				while ( c.hasNext() ) {
					var sie = c.next();
					var pi = store.primaryIndex.get(sie.getTid());
					Assert.assertEquals(sie.getKey(), pi.orElseThrow().get(1,Long.class));
					Assert.assertEquals(sie.getTimestamp(), pi.orElseThrow().getT1());
					count++;
				}
				Assert.assertEquals(eventCount,count);
			}
		}
	}

	//////////////////////////////EPA OPTIMIZATION////////////////////////////////

	@Test
	public void testEPAStreamMatch() throws IOException {
		int eventCount = 1024;

		Stream query = new Stream(tabConfig.getName());

		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			var result = tree.optimizeEPA(query);
			Assert.assertTrue(result instanceof CursorSourceEPA);
		}
	}

	@Test
	public void testEPAStreamNameMismatch() throws IOException {
		int eventCount = 1024;

		Stream query = new Stream("HELLO");

		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			var result = tree.optimizeEPA(query);
			Assert.assertEquals(query, result);
		}
	}

	@Test
	public void testEPAFilterOK() throws IOException {
		int eventCount = 1024;

		EPA query =  new Filter(new Stream(tabConfig.getName()), new True());

		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			var result = tree.optimizeEPA(query);
			Assert.assertTrue(result instanceof CursorSourceEPA);
		}
	}

	@Test
	public void testEPAStreamFallbackOK() throws IOException {
		int eventCount = 1024;

		class UDO extends UserDefinedEPA {

			public UDO(EPA input) {
				super(input);
			}
			@Override
			public void initialize(EventChannel... eventChannels) throws EPException {

			}

			@Override
			public void process(EventChannel eventChannel, Event event) {

			}

			@Override
			public void destroy(boolean b) throws EPException {

			}

			@Override
			public EventSchema computeOutputSchema(EventSchema... eventSchemas) throws SchemaException, IncompatibleTypeException {
				return eventSchemas[0];
			}

			@Override
			public UDO replaceInput(int i, EPA epa) {
				if ( i != 0 )
					throw new IllegalArgumentException("Invalid input index: " + i);
				return new UDO(epa);
			}
		}


		EPA query =  new UDO(new Stream(tabConfig.getName()));

		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < eventCount; i++)
				tree.insert(createDefaultEvent(i, eventCount));

			var result = tree.optimizeEPA( query);
			Assert.assertTrue(result instanceof UserDefinedEPA);
			Assert.assertTrue(result.getInputEPAs()[0] instanceof CursorSourceEPA);
		}
	}



	//////////////////////////////OUT OF ORDER MERGING////////////////////////////////

	/*
	private void insertOutOfOrder(AbstractTABPlusEventStore store, int totalCount, int outOfOrderCount)
			throws IOException {
		assert totalCount - outOfOrderCount > 2;
		final int upper = (totalCount - outOfOrderCount) / 2;

		for (long i = 0; i < upper; i++) {
			store.insert(createDefaultEvent(i,totalCount) );
		}

		for (long i = upper + outOfOrderCount; i < totalCount; i++) {
			store.insert(createDefaultEvent(i,totalCount));
		}

		for (long i = upper; i < upper + outOfOrderCount; i++) {
			store.insert(createDefaultEvent(i,totalCount));
		}
	}


	@Test
	public void testOutOfOrderInsertMerge() throws IOException {
		final int numValues = 1024;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			insertOutOfOrder(tree, numValues, outOfOrderSize+1);
			validateLinear(tree, numValues);
		}
		oooReopen(numValues);
	}

	@Test
	public void testOutOfOrderMergeNoSplitWOFlank() throws IOException {
		final int numValues = 1024;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			tree.insert(createDefaultEvent(0,numValues));

			// GAP
			for (int i = 2; i < numValues; i++) {
				tree.insert(createDefaultEvent(i,numValues));
			}

			// Insert ooo
			tree.insert(createDefaultEvent(1,numValues));

			validateLinear(tree, numValues);
		}

		oooReopen(numValues);
	}

	@Test
	public void testOutOfOrderMergeSplitWOFlank() throws IOException {
		final int numValues = eventsPerLeaf*9/2;
		final int gapValue = eventsPerLeaf*3/2;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			tree.insert(createDefaultEvent(0,numValues));

			// GAP
			for (int i = gapValue; i < numValues; i++) {
				tree.insert(createDefaultEvent(i,numValues));
			}

			// Insert ooo
			for (int i = 1; i < gapValue; i++)
				tree.insert(createDefaultEvent(i,numValues));

			validateLinear(tree, numValues);
		}

		oooReopen(numValues);
	}

	@Test
	public void testOutOfOrderMergeNoSplitInFlank() throws IOException {
		final int numValues = 4 * eventsPerLeaf;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < numValues - 2; i++)
				tree.insert( createDefaultEvent(i,numValues) );

			// GAP
			for (int i = numValues - 1; i < numValues; i++) {
				tree.insert(createDefaultEvent(i,numValues));
			}

			// Insert ooo
			tree.insert(createDefaultEvent(numValues-2,numValues));

			validateLinear(tree, numValues);
		}

		oooReopen(numValues);
	}

	@Test
	public void testOutOfOrderMergeSplitInFlank() throws IOException {
		final int numValues = 4*eventsPerLeaf;
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 0; i < numValues - eventsPerLeaf; i++)
				tree.insert(createDefaultEvent(i,numValues));

			// GAP
			for (int i = numValues - 1; i < numValues; i++) {
				tree.insert(createDefaultEvent(i,numValues));
			}

			// Insert ooo
			for (int i = numValues - eventsPerLeaf; i < numValues - 1; i++)
				tree.insert(createDefaultEvent(i,numValues));

			validateLinear(tree, numValues);
		}

		oooReopen(numValues);
	}

	@Test
	public void testOutOfOrderGrow() throws IOException {
		final int numValues = eventsPerLeaf + 1;

		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			for (int i = 1; i < numValues; i++)
				tree.insert(createDefaultEvent(i,numValues));

			// Insert ooo
			tree.insert(createDefaultEvent(0, numValues));

			validateLinear(tree, numValues);
		}

		oooReopen(numValues);
	}

	private void oooReopen(int numValues) throws IOException {
		// Re-Open
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			validateLinear(tree, numValues);

			// Insert more
			for (int i = numValues; i < 2 * numValues; i++) {
				tree.insert(createDefaultEvent(i,numValues));
			}

			validateLinear(tree, 2 * numValues);
		}

		// Re-Open
		try (var tree = createTree(tabConfig,outOfOrderSize,schema,materializedAggregates)) {
			validateLinear(tree, 2 * numValues);
		}
	}

	private void validateLinear(AbstractTABPlusEventStore tree, int numValues)
			throws IllegalStateException, IOException {
		try (var all = tree.scan().open()) {
			int i = 0;
			while (all.hasNext()) {
				var check = all.next();
				Assert.assertEquals(i, check.get(0,Long.class).intValue());
				i++;
			}
			Assert.assertEquals(numValues, i);
		}
	}


	 */

	private static Event createDefaultEvent(long i, long totalCount) {
		return new SimpleEvent(new Object[] { i, totalCount - i - 1 }, i );
	}

}
