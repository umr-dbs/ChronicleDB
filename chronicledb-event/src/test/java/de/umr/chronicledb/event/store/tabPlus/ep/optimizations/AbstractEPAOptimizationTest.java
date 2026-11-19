package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;
import de.umr.chronicledb.event.store.event.SimpleSystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationConfig;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeCount;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeSum;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.EventCount;
import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStoreFactory;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.InMemoryOutOfOrderQueue;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.impl.BPlusSecondaryIndex;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceLong;
import de.umr.chronicledb.event.util.TestUtil;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.buffer.BufferFactory;
import de.umr.chronicledb.io.buffer.impl.MapBuffer;
import de.umr.chronicledb.io.buffer.impl.eviction.LRUEviction;
import de.umr.chronicledb.io.container.ContainerFactory;
import de.umr.chronicledb.io.container.impl.BlockFileContainer;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.event.Event;
import de.umr.event.ex.EPException;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import de.umr.jepc.v2.api.EPProvider;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.provider.EventSink;
import de.umr.jepc.v2.bridges.nat.NativeBridge;
import de.umr.jepc.v2.provider.def.DefaultEPProvider;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Map;

public abstract class AbstractEPAOptimizationTest {
    private static final Path dir			= TestUtil.TEST_ROOT_DIR.resolve("tabPlus").resolve("epa");

    private static final String				name		= "test";

    private static final int				blockSize	= 8192;

    private static final float				spare		= 0.1f;

    private static final int				bufferSize	= 100;

    private static final int 				outOfOrderSize = 200;

    protected final int eventsPerLeaf;

    protected final EventSchema schema;

    protected final EventAggregationConfig materializedAggregates;

    protected final TABPlusConfig<SystemTimeKey, SystemTimeEvent> tabConfig;

    protected final OutOfOrderStoreFactory oooFactory;

    private final BlockFactory blockFactory = new ByteBufferBlockFactory(false, ByteOrder.nativeOrder());

    private final ContainerFactory cf = (directory, name, blockFactory, blockSize) -> new BlockFileContainer(directory, name, blockSize, false, blockFactory);

    private final BufferFactory bf = new BufferFactory() {
        @Override
        public <KE, VA> Buffer<KE, VA> create(int size, BufferBackend<KE, VA> backend) {
            return new MapBuffer<>(size, backend, new LRUEviction<>());
        }
    };

    private final ContainerStorageConfig csc = ContainerStorageConfig.create( cf, bf );

    protected final static GeometryFactory geom = new GeometryFactory();

    public AbstractEPAOptimizationTest() {
        schema = new EventSchema(
                new Attribute("inc", Attribute.DataType.LONG),
                new Attribute("dec", Attribute.DataType.LONG));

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


        oooFactory = new OutOfOrderStoreFactory() {
            @Override
            public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
                                                                                           TABPlusIndexValueDescription<Key, Value> description)  {
                        return new InMemoryOutOfOrderQueue<>(description, outOfOrderSize);
            }
        };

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
        var e = createDefaultEvent(1,1);
        while (	p.append(e, tabConfig.getValueDescription()).isPresent() );

        this.eventsPerLeaf = p.getEntryCount();
    }

    @Before
    public void setUp() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @After
    public void tearDown() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    protected static SystemTimeEvent createDefaultEvent(long i, long totalCount) {
        return new SimpleSystemTimeEvent(new Object[] { i, totalCount - i - 1 }, i, i);
    }

    protected static SystemTimeEvent createDefaultPointEvent(long i, long totalCount) {
        return new SimpleSystemTimeEvent(new Object[] {geom.createPoint(new Coordinate(i, i)), geom.createPoint(new Coordinate(totalCount - i, totalCount - i))}, i, i);
    }

    protected Map<Attribute, SecondaryIndex<?>> getSecondaryIndexes() {
        return Map.of();
    }

    protected final TABPlusEventStore createStore() throws IOException {



        ContainerStorageConfig csc = ContainerStorageConfig.create( cf, bf );

        SystemTimeSequenceProvider systemTimeSequenceProvider = new SystemTimeSequenceLong();
        systemTimeSequenceProvider.loadSystemTimeSequence(-1L);

        return new TABPlusEventStore(
                tabConfig.getName(),
                new AbstractTABPlusEventStore.TABFactory<>() {
                    @Override
                    public TABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
                        return new TABPlusTree<>(tabConfig, csc, callback);
                    }

                    @Override
                    public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
                        return tabConfig;
                    }

                    @Override
                    public ContainerStorageConfig getStorageConfig() {
                        return csc;
                    }
                },
                getSecondaryIndexes(),
                oooFactory.create(tabConfig.getDirectory(), tabConfig.getName(), tabConfig.getValueDescription()),
                schema,
                materializedAggregates,
                systemTimeSequenceProvider
        );
    }

    protected final TABPlusEventStore createStoreWithSI(String attr) throws IOException {
        SystemTimeSequenceProvider systemTimeSequenceProvider = new SystemTimeSequenceLong();
        systemTimeSequenceProvider.loadSystemTimeSequence(-1L);

        return new TABPlusEventStore(
                tabConfig.getName(),
                new AbstractTABPlusEventStore.TABFactory<>() {
                    @Override
                    public TABPlusTree<SystemTimeKey, SystemTimeEvent> create(IndexModificationCallback<SystemTimeEvent> callback) throws IOException {
                        return new TABPlusTree<>(tabConfig, csc, callback);
                    }

                    @Override
                    public TABPlusConfig<SystemTimeKey, SystemTimeEvent> getConfig() {
                        return tabConfig;
                    }

                    @Override
                    public ContainerStorageConfig getStorageConfig() {
                        return csc;
                    }
                },
                Map.of(schema.byName(attr), BPlusSecondaryIndex.create(tabConfig.getDirectory(), tabConfig.getName() + "_SI", blockFactory, schema.byName(attr), blockSize, bufferSize, csc)),
                oooFactory.create(tabConfig.getDirectory(), tabConfig.getName() + "_SI", tabConfig.getValueDescription()),
                schema,
                materializedAggregates,
                systemTimeSequenceProvider
        );
    }


    protected final void validateResults(Iterator<Event> results, TABPlusEventStore store, EPA originalQuery, Range<Long> timeInterval) throws EPException, IOException {
        EPProvider provider = new DefaultEPProvider( new NativeBridge() );
        var streamHandle = provider.registerExternalStream(store.getStreamName(), store.getSchema());
        var queryHandle   = provider.createQuery("validationQuery", originalQuery);

        var sink = new EventSink() {
            @Override
            public void receiveEvent(Event event) {
                if (!results.hasNext()) {
                    Assert.fail("Optimized version is missing result: " + event);
                    return;
                }
                var chk = results.next();
                Assert.assertEquals("t1", event.getT1(), chk.getT1());
                Assert.assertEquals("t2", event.getT2(), chk.getT2());
                Assert.assertEquals("attribute count",
                        event.getNumberOfAttributes(), chk.getNumberOfAttributes());
                for (int i = 0; i < event.getNumberOfAttributes(); i++)
                    Assert.assertEquals("attribute " + i, event.get(i), chk.get(i));
            }
        };

        provider.registerSink(queryHandle, sink);

        try ( var input = store.scan(timeInterval).open() )  {
            while ( input.hasNext() )
                streamHandle.pushEvent( input.next() );

            if ( results.hasNext() )
                Assert.fail("Optimized version has additional result: " + results.next());
        } finally {
            provider.destroy();
        }
    }
}
