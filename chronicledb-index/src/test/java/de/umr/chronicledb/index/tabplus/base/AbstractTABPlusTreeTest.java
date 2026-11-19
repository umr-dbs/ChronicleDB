package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.common.serialization.primitives.StringSerializer;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.TreeIndexForwardVisitor;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.Square;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.SquareSerializer;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.SquareWNull;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil.SquareWNullSerializer;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationConfig;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.LeafPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.index.util.TestUtil;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.raw.impl.FileChannelBlockIO;
import de.umr.chronicledb.io.util.IOUtil;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 *
 */
@RunWith(Parameterized.class)
public abstract class AbstractTABPlusTreeTest {

    static class TestCallback<T> implements IndexModificationCallback<T> {

        final Map<T, TID> mappings = new HashMap<>();


        @Override
        public void inserted(T t, TID id) {
            mappings.put(t, id);
        }

        @Override
        public void moved(T t, TID idOld, TID idNew) {
            var old = mappings.put(t, idNew);
            if (old == null || !old.equals(idOld))
                throw new IllegalStateException("Something went wrong!");
        }
    }


    @Parameterized.Parameters(name = "useInsert={0}, orderedBulkInsert={1}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][]{
                {false, false},
//                {false, true},
//                {true, false},
//                {true, true}
        });
    }


    private final Path dir = TestUtil.TEST_ROOT_DIR
            .resolve("tabPlusTree");

    private final String name = "test";

    private final int blockSize = 256;

    private final int bufferSize = 100;

    private final float spare = 0.1f;

    private final Aggregate<Square, Long, Long> persistentAggregate = new Aggregate<>() {

        @Override
        public String getId() {
            return "sqMin";
        }

        @Override
        public Long lift(
                Square in) {
            return in.squareValue;
        }

        @Override
        public Long merge(
                Long left,
                Long right) {
            return Math.min(
                    left,
                    right);
        }

        @Override
        public Long lower(
                Long in) {
            return in;
        }

    };

    private final Aggregate<Square, Long, Long> transientAggregate = new Aggregate<>() {

        @Override
        public String getId() {
            return "ks";
        }

        @Override
        public Long lift(
                Square in) {
            return in.value;
        }

        @Override
        public Long merge(
                Long left,
                Long right) {
            return left
                    + right;
        }

        @Override
        public Long lower(
                Long in) {
            return in;
        }

    };

    private final Aggregate<SquareWNull, Long, Long> nullableAggregate = new Aggregate<>() {

        @Override
        public String getId() {
            return "nCount";
        }

        @Override
        public Long lift(
                SquareWNull in) {
            return (in.nullable == null)
                    ? null
                    : 1L;
        }

        @Override
        public Long merge(
                Long left,
                Long right) {
            if (left == null)
                return right;
            else if (right == null)
                return left;
            else
                return left
                        + right;
        }

        @Override
        public Long lower(
                Long in) {
            return in;
        }

    };

    private final Aggregate<SquareWNull, Long, Long> transientNullableAggregate = new Aggregate<>() {

        @Override
        public String getId() {
            return "nSum";
        }

        @Override
        public Long lift(
                SquareWNull in) {
            return in.nullable;
        }

        @Override
        public Long merge(
                Long left,
                Long right) {
            if (left == null)
                return right;
            else if (right == null)
                return left;
            else
                return left
                        + right;
        }

        @Override
        public Long lower(
                Long in) {
            return in;
        }
    };

    private final TABPlusIndexValueDescription<Long, Square> squareDescription;

    private final TABPlusIndexValueDescription<Long, SquareWNull> nullableDescription;

    private final int squaresPerLeaf;

    private final int nullableSquaresPerLeaf;

    private final TABPlusConfig<Long, Square> config;

    private final TABPlusConfig<Long, SquareWNull> nullableConfig;

    private final boolean useInsert;

    private final boolean orderedBulkInsert;

    protected AbstractTABPlusTreeTest(boolean useInsert, boolean orderedBulkInsert) {
        this.useInsert = useInsert;
        this.orderedBulkInsert = orderedBulkInsert;
        AggregationConfig<Square> aggregationConfig = new AggregationConfig<>(
                List.of(new PersistentAggregate<>(persistentAggregate, new LongSerializer())));

        this.squareDescription = new TABPlusIndexValueDescription<>(sq -> sq.value, new LongSerializer(),
                new SquareSerializer(), aggregationConfig, bb -> bb.getLong(bb.position()));

        AggregationConfig<SquareWNull> nAggregationConfig = new AggregationConfig<>(
                List.of(new PersistentAggregate<>(nullableAggregate, new LongSerializer())));

        this.nullableDescription = new TABPlusIndexValueDescription<>(sq -> sq.value, new LongSerializer(),
                new SquareWNullSerializer(), nAggregationConfig, bb -> bb.getLong(bb.position()));

        BlockFactory blockFactory = new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN);

//		OutOfOrderStoreFactory ooosf = new OutOfOrderStoreFactory() {
//
//			@Override
//			public <Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create(Path directory, String name,
//					TABPlusIndexValueDescription<Key, Value> description)  {
//
//				return unorderedOOOMerge
//						? new InMemoryDirectOutOfOrderQueue<>(description, outOfOrderSize)
//				  		: new InMemoryOutOfOrderQueue<>(description, outOfOrderSize);
//			}
//		};

        this.config = new TABPlusConfig<>(squareDescription, dir, name, blockFactory, blockSize, bufferSize,
                spare);

        this.nullableConfig = new TABPlusConfig<>(nullableDescription, dir, name, blockFactory, blockSize,
                bufferSize, spare);

        {
            LeafPage<Long, Square> lp = AbstractTABPlusTree
                    .newPage(TABPlusPage.LEAF_LEVEL, OptionalLong.empty(), config).asLeaf();
            Square test = new Square(3);
            while (lp.append(test, squareDescription).isPresent()) {
            }
            this.squaresPerLeaf = lp.getEntryCount();
        }

        {
            LeafPage<Long, SquareWNull> lp = AbstractTABPlusTree
                    .newPage(TABPlusPage.LEAF_LEVEL, OptionalLong.empty(), nullableConfig).asLeaf();
            SquareWNull test = new SquareWNull(3, false);
            while (lp.append(test, nullableDescription).isPresent()) {
            }
            this.nullableSquaresPerLeaf = lp.getEntryCount();
        }
    }

    private <Key extends Comparable<Key>, Value> AbstractTABPlusTree<Key, Value> createTree(
            TABPlusConfig<Key, Value> config) throws IOException {
        return createTree(config, IndexModificationCallback.noopCallback());
    }

    protected abstract <Key extends Comparable<Key>, Value> AbstractTABPlusTree<Key, Value> createTree(
            TABPlusConfig<Key, Value> config, IndexModificationCallback<Value> callback) throws IOException;

    @Before
    public void setUp() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @After
    public void tearDown() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    private static class StrPair {

        private final long key;
        private final String value;

        public StrPair(long key, String value) {
            this.key = key;
            this.value = value;
        }
    }

    protected final <K extends Comparable<K>, V> void doInsert(AbstractTABPlusTree<K, V> tree, V value) throws IOException {
        if (useInsert)
            tree.insert(value);
        else
            tree.append(value);
    }


    @Test(expected = IllegalArgumentException.class)
    public void testInsertValueTooLargeEmptyLeaf() throws IOException {

        TABPlusIndexValueDescription<Long, StrPair> vd = new TABPlusIndexValueDescription<>(x -> x.key,
                new LongSerializer(), new Serializer<StrPair>() {

            final Serializer<Long> ks = new LongSerializer();
            final Serializer<String> ss = new StringSerializer();

            @Override
            public void serialize(StrPair value, ByteBuffer target) throws BufferOverflowException {
                ks.serialize(value.key, target);
                ss.serialize(value.value, target);
            }

            @Override
            public StrPair deserialize(ByteBuffer src) throws BufferUnderflowException {
                return new StrPair(ks.deserialize(src), ss.deserialize(src));
            }
        }, AggregationConfig.emptyConfig());

        var strCfg = new TABPlusConfig<>(vd, config.getDirectory(), config.getName(), config.getBlockFactory(),
                config.getBlockSize(), config.getBufferSize(), config.getSpare());

        try (var tree = createTree(strCfg)) {

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < blockSize; i++) {
                sb.append('a');
            }
            doInsert(tree, new StrPair(0L, sb.toString()));

        }
    }


    @Test(expected = IllegalArgumentException.class)
    public void testIllegalName() throws IOException {
        TABPlusConfig<Long, Square> nc = new TABPlusConfig<>(
                config.getValueDescription(),
                config.getDirectory(),
                "1234-asdf",
                config.getBlockFactory(),
                config.getBlockSize(),
                config.getBufferSize(),
                config.getSpare());
        createTree(nc);
    }

    @Test(expected = IllegalStateException.class)
    public void testInsertClosed() throws IOException {
        try (var tree = createTree(config)) {
            tree.close();
            doInsert(tree, new Square(0));
        }
    }

    @Test(expected = IllegalStateException.class)
    public void testScanClosed() throws IOException {
        try (var tree = createTree(config)) {
            tree.close();
            tree.scan();
        }
    }

    @Test(expected = IllegalStateException.class)
    public void testRangeQueryClosed() throws IOException {
        try (var tree = createTree(config)) {
            tree.close();
            tree.scan(new Range<>(0L, 5L, true, false));
        }
    }

    @Test
    public void testDoubleClose() throws IOException {
        try (var tree = createTree(config)) {
            Assert.assertTrue(tree.isOpen());
            tree.close();
            Assert.assertFalse(tree.isOpen());
            tree.close();
            Assert.assertFalse(tree.isOpen());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInsertValueTooLargeRollOver() throws IOException {
        TABPlusIndexValueDescription<Long, StrPair> vd = new TABPlusIndexValueDescription<>(x -> x.key,
                new LongSerializer(), new Serializer<>() {

            final Serializer<Long> ks = new LongSerializer();
            final Serializer<String> ss = new StringSerializer();

            @Override
            public void serialize(StrPair value, ByteBuffer target) throws BufferOverflowException {
                ks.serialize(value.key, target);
                ss.serialize(value.value, target);
            }

            @Override
            public StrPair deserialize(ByteBuffer src) throws BufferUnderflowException {
                return new StrPair(ks.deserialize(src), ss.deserialize(src));
            }
        }, AggregationConfig.emptyConfig());

        var strCfg = new TABPlusConfig<>(vd, config.getDirectory(), config.getName(), config.getBlockFactory(),
                config.getBlockSize(), config.getBufferSize(), config.getSpare());

        try (var tree = createTree(strCfg)) {

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < blockSize; i++) {
                sb.append('a');
            }
            doInsert(tree, new StrPair(0L, "Hello!"));
            doInsert(tree, new StrPair(1L, sb.toString()));
        }
    }

    @Test
    public void testInsertSingleLeafLevels() throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {

            final int numValues = 6;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (Cursor<Square> all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testInsertThreeLevels() throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {

            final int numValues = 500;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (Cursor<Square> all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testScan() throws IOException {
        try (var tree = createTree(config)) {

            final int numValues = 100;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (Cursor<Square> all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }

    @Test
    public void evalInsert() throws IOException {
        System.out.println("========================================================");

        try (var tree = createTree(config)) {
            final int numValues = 20;

            System.out.print("Warming up... ");
            long time = -System.currentTimeMillis();
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }
            time += System.currentTimeMillis();
            System.out.println(" DONE (" + time + " ms)");
            IOUtil.deleteDirectoryRecursively(dir);

        }

        {
            System.out.print("Measuring... ");
            try (var tree = createTree(config)) {
                final int numValues = 1_000_000;

                long time = -System.currentTimeMillis();
                for (int i = 0; i < numValues; i++) {
                    doInsert(tree, new Square(i));
                }
                time += System.currentTimeMillis();

                double sizeMiB = getFileSize(dir, name) / 1024.0 / 1024;

                double rate = sizeMiB / (time / 1000.0);


                System.out.println(" Done!");
                System.out.println(" Event count   : " + numValues);
                System.out.println(" Ingestion Time: " + time + " ms");
                System.out.println(" Ingestion Rate: " + (1000.0 * numValues / time) + " events/s");
                System.out.println(" Write Rate    : " + rate + " MiB/s");
                IOUtil.deleteDirectoryRecursively(dir);

            }
        }
        System.out.println("========================================================");

    }

    private static long getFileSize( Path basePath, String name ) throws IOException {
        return Files.find(basePath, 1, (p, a) ->
                p.getFileName().toString().startsWith(name + ".")
        ).map( p -> {
            try {
                return Files.size(p);
            } catch (IOException ioException) {
                return 0L;
            }
        }).reduce(0L, (x,y) -> x+y );
    }







    @Test
    public void testRangeQueryNoFlank() throws IOException {
        try (var tree = createTree(config)) {

            final int numValues = 100;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }
            try (var all = tree.scan(new Range<>(35L, 70L, true, false)).open()) {
                int i = 35;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(70, i);
            }
        }
    }

    @Test
    public void testRangeQueryFlankOnly() throws IOException {
        try (var tree = createTree(config)) {

            final int numValues = 100;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan(new Range<>(99L, 120L, true, false)).open()) {
                int i = 99;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(100, i);
            }
        }
    }

    @Test
    public void testRangeQueryOutOfRangeLeft() throws IOException {
        try (var tree = createTree(config)) {

            final int numValues = 100;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan(new Range<>(-10L, -5L, true, false)).open()) {
                Assert.assertFalse(all.hasNext());
            }
        }
    }

    @Test
    public void testRangeQueryOutOfRangeRight() throws IOException {
        try (var tree = createTree(config)) {

            final int numValues = 100;

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan(new Range<>(105L, 110L, true, false)).open()) {
                Assert.assertFalse(all.hasNext());
            }
        }
    }

    @Test
    public void testOpenSingleLeaf() throws IOException {
        testOpen(6);
    }

    @Test
    public void testOpenTwoLevels() throws IOException {
        testOpen(100);
    }

    @Test
    public void testOpenThreeLevels() throws IOException {
        testOpen(500);
    }

    private void testOpen(int numValues) throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOpenThreeLevelsSpareChangeGrow() throws IOException {
        testOpenSpareChange(500, spare * 2, spare);
    }

    @Test
    public void testOpenThreeLevelsSpareChangeShrink() throws IOException {
        testOpenSpareChange(500, spare, spare * 2);
    }

    private void testOpenSpareChange(int numValues, float loadSpare, float openSpare) throws IOException {
        TestCallback<Square> callback = new TestCallback<>();

        var loadConfig = new TABPlusConfig<>(config.getValueDescription(), config.getDirectory(), config.getName(),
                config.getBlockFactory(), config.getBlockSize(), config.getBufferSize(),
                loadSpare);

        try (var tree = createTree(loadConfig, callback)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);

        }

        var openConfig = new TABPlusConfig<>(config.getValueDescription(), config.getDirectory(), config.getName(),
                config.getBlockFactory(), config.getBlockSize(), config.getBufferSize(),
                openSpare);

        try (var tree = createTree(openConfig, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        // Insert more
        try (var tree = createTree(openConfig, callback)) {
            for (int i = numValues; i < 2 * numValues; i++) {
                doInsert(tree, new Square(i));
            }
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(2 * numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        try (var tree = createTree(openConfig, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(2 * numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testBruteFoceRecoverySingleLeaf() throws IOException {
        testOpen(15);
    }

    @Test
    public void testBruteForceRecoveryTwoLevels() throws IOException {
        int count = 5 + squaresPerLeaf * IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        testBruteFoceRecovery(count);
    }

    @Test
    public void testBruteForceRecoveryThreeLevels() throws IOException {
        int ies = IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        int count = 5 + squaresPerLeaf * ies * ies;
        testBruteFoceRecovery(count);
    }

    private void testBruteFoceRecovery(int numValues) throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);

        }

        int expected = numValues;

        try (FileChannelBlockIO fbio = new FileChannelBlockIO(dir.resolve(name + ".flk"), config.getBlockSize(), false)) {
            var b = config.getBlockFactory().create(config.getBlockSize());
            fbio.readBlock(0, b);
            expected -= TABPlusPage.load(config, b).asLeaf().getEntryCount();
        }

        // Delete flank file
        Files.delete(dir.resolve(name + ".flk"));

        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(expected, i);
            }

            validateAggregate(tree, persistentAggregate);
            // FAIL
//			TODO: What about secondary indexes after loosing the flank?
//			validateCallback(tree,callback);


            // Re-insert missing
            for (int i = expected; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        // Close and re-open
        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOutdatedFlankRootValid() throws IOException {
        testOutdatedFlankFileRecovery(15, 45);
    }

    @Test
    public void testOutdatedFlankOutdatedRoot() throws IOException {
        int ies = IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        testOutdatedFlankFileRecovery(45, squaresPerLeaf * ies * 2 + 1);
    }

    private void testOutdatedFlankFileRecovery(int stateValues, int allValues) throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < stateValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(stateValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        /// Save Flank-File
        Path flank = dir.resolve(name + ".flk");
        Path backup = dir.resolve(name + ".flkb");

        Files.copy(flank, backup);

        try (var tree = createTree(config, callback)) {
            for (int i = stateValues; i < allValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(allValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        int expected = allValues;

        try (var fbio = new FileChannelBlockIO(dir.resolve(name + ".flk"), config.getBlockSize(), false)) {
            var b = config.getBlockFactory().create(config.getBlockSize());
            fbio.readBlock(0, b);
            expected -= TABPlusPage.load(config, b).asLeaf().getEntryCount();
        }

        Files.copy(backup, flank, StandardCopyOption.REPLACE_EXISTING);


        // Close and re-open
        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(expected, i);
            }
            validateAggregate(tree, persistentAggregate);

            // FAIL
//			TODO: What about secondary indexes after loosing the flank?
//			validateCallback(tree,config);


            // Re-insert missing
            for (int i = expected; i < allValues; i++) {
                doInsert(tree, new Square(i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(allValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        // Close and re-open
        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(allValues, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }
    }

    ////////////////////////////// AGGREGATES ////////////////////////////////

    @Test
    public void testNonMaterialitzedEmpty() throws IOException {
        final int numValues = 0;

        testAggregate(transientAggregate, numValues);
    }

    @Test
    public void testNonMaterialitzedLeafOnly() throws IOException {
        final int numValues = squaresPerLeaf - 2;

        testAggregate(transientAggregate, numValues);
    }

    @Test
    public void testNonMaterialitzedThreeLevels() throws IOException {
        final int indexEntries = IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        final int numValues = squaresPerLeaf * indexEntries * indexEntries * (indexEntries / 2);
        testAggregate(transientAggregate, numValues);
    }

    @Test
    public void testMaterialitzedEmpty() throws IOException {
        final int numValues = 0;
        testAggregate(persistentAggregate, numValues);
    }

    @Test
    public void testMaterialitzedLeafOnly() throws IOException {
        final int numValues = squaresPerLeaf - 2;
        testAggregate(persistentAggregate, numValues);
    }

    @Test
    public void testMaterialitzedThreeLevels() throws IOException {
        final int indexEntries = IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        final int numValues = squaresPerLeaf * indexEntries * indexEntries * (indexEntries / 2);
        testAggregate(persistentAggregate, numValues);
    }

    private <M, O> void testAggregate(Aggregate<Square, M, O> agg, int numValues) throws IOException {
        final long entriesPerLeaf = squaresPerLeaf;

        try (var tree = createTree(config, IndexModificationCallback.noopCallback())) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            // Full
            validateAggregate(tree, agg);

            // OOR left
            validateAggregate(tree, agg, new Range<>(-50L, 0L, true, false));
            validateAggregate(tree, agg, new Range<>(-50L, -1L, true, false));

            // OOR Right
            validateAggregate(tree, agg, new Range<>(numValues - 1L, numValues + 100L, false, false));
            validateAggregate(tree, agg, new Range<>((long) numValues, numValues + 100L, true, false));

            // Single entry
            validateAggregate(tree, agg, new Range<Long>(0L, 1L, true, false));
            validateAggregate(tree, agg, new Range<Long>(numValues / 2L, numValues / 2L + 1L, true, false));
            validateAggregate(tree, agg, new Range<Long>(numValues - 1L, (long) numValues, true, false));

            // Range single leaf
            validateAggregate(tree, agg, new Range<Long>(2L, 8L, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(entriesPerLeaf * 5L + 2, entriesPerLeaf * 5L + 8, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(numValues / entriesPerLeaf * entriesPerLeaf, (long) numValues, true, true));

            // Range multiple leaves
            validateAggregate(tree, agg, new Range<Long>(2L, 2L + 4 * entriesPerLeaf, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(entriesPerLeaf * 5L + 2, entriesPerLeaf * 9L + 8, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(Math.min(numValues, entriesPerLeaf * 5L + 2), (long) numValues, true, true));
        }
    }

    private <I, M, O> void validateAggregate(AbstractTABPlusTree<Long, I> tree, Aggregate<I, M, O> agg)
            throws IOException {

        Optional<O> chk = tree.getAggregate(agg);

        M calc = null;

        try (var sc = tree.scan().open()) {

            while (sc.hasNext()) {
                I v = sc.next();
                if (calc == null)
                    calc = agg.lift(v);
                else
                    calc = agg.merge(calc, agg.lift(v));
            }
        }
        Assert.assertEquals(Optional.ofNullable(agg.lower(calc)), chk);
    }

    private <I, M, O> void validateAggregate(AbstractTABPlusTree<Long, I> tree, Aggregate<I, M, O> agg,
                                             Range<Long> keyRange) throws IOException {

        Optional<O> chk = tree.getAggregate(keyRange, agg);

        M calc = null;

        try (var sc = tree.scan(keyRange).open()) {

            while (sc.hasNext()) {
                I v = sc.next();
                if (calc == null)
                    calc = agg.lift(v);
                else
                    calc = agg.merge(calc, agg.lift(v));
            }
        }
        Assert.assertEquals(Optional.ofNullable(agg.lower(calc)), chk);
    }

    //////////////////////////////AGGREGATES NULLABLE////////////////////////////////

    @Test
    public void testNonMaterialitzedNullableLeafOnly() throws IOException {
        final int numValues = 5;

        testNullableAggregate(transientNullableAggregate, numValues);
    }

    @Test
    public void testNonMaterialitzedNullableThreeLevels() throws IOException {
        final int indexEntries = IndexPage.getIndexEntryCount(blockSize, spare, config.getValueDescription());
        final int numValues = nullableSquaresPerLeaf * indexEntries * indexEntries * (indexEntries / 2);
        testNullableAggregate(transientNullableAggregate, numValues);
    }

    @Test
    public void testMaterialitzedNullableLeafOnly() throws IOException {
        final int numValues = nullableSquaresPerLeaf - 2;
        testNullableAggregate(nullableAggregate, numValues);
    }

    @Test
    public void testMaterialitzedNullableEmptyPages() throws IOException {
        final int numValues = 1024;

        try (var tree = createTree(nullableConfig)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new SquareWNull(i, i > 9 && i < 42));
            }
            validateAggregate(tree, nullableAggregate);
            validateAggregate(tree, transientNullableAggregate);
        }
    }

    @Test
    public void testMaterialitzedNullableThreeLevels() throws IOException {
        final int indexEntries = IndexPage.getIndexEntryCount(blockSize, spare, nullableConfig.getValueDescription());
        final int numValues = nullableSquaresPerLeaf * indexEntries * indexEntries * (indexEntries / 2);
        testNullableAggregate(nullableAggregate, numValues);
    }

    private <M, O> void testNullableAggregate(Aggregate<SquareWNull, M, O> agg, int numValues) throws IOException {
        final long entriesPerLeaf = nullableSquaresPerLeaf;

        try (var tree = createTree(nullableConfig)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new SquareWNull(i, i % 2 == 1));
            }

            // Full
            validateAggregate(tree, agg);

            // OOR left
            validateAggregate(tree, agg, new Range<>(-50L, 0L, true, false));
            validateAggregate(tree, agg, new Range<>(-50L, -1L, true, false));

            // OOR Right
            validateAggregate(tree, agg, new Range<>(numValues - 1L, numValues + 100L, false, false));
            validateAggregate(tree, agg, new Range<>((long) numValues, numValues + 100L, true, false));

            // Single entry
            validateAggregate(tree, agg, new Range<Long>(0L, 1L, true, false));
            validateAggregate(tree, agg, new Range<Long>(numValues / 2L, numValues / 2L + 1L, true, false));
            validateAggregate(tree, agg, new Range<Long>(numValues - 1L, (long) numValues, true, false));

            // Range single leaf
            validateAggregate(tree, agg, new Range<Long>(2L, 8L, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(entriesPerLeaf * 5L + 2, entriesPerLeaf * 5L + 8, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(numValues / entriesPerLeaf * entriesPerLeaf, (long) numValues, true, true));

            // Range multiple leaves
            validateAggregate(tree, agg, new Range<Long>(2L, 2L + 4 * entriesPerLeaf, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(entriesPerLeaf * 5L + 2, entriesPerLeaf * 9L + 8, true, false));
            validateAggregate(tree, agg,
                    new Range<Long>(Math.min(numValues, entriesPerLeaf * 5L + 2), (long) numValues, true, true));
        }
    }

    //////////////////////////////DIRECT TID ACCESS////////////////////////////////

    @Test
    public void testTIDAccessOK() throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        final int numValues = 1024;

        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testTIDAccessIDChange() throws IOException {
        TestCallback<Square> callback = new TestCallback<>();
        int numValues = 2 * squaresPerLeaf - 2;

        try (var tree = createTree(config, callback)) {
            int i = 0;
            for (; i < squaresPerLeaf; i++) {
                tree.append(new Square(i));
            }
            validateCallback(tree, callback);

            // Reserve an id;
            tree.storage.getContainer().reserve();

            for (; i < numValues; i++) {
                tree.append(new Square(i));
            }

            validateCallback(tree, callback);
        }
    }


    @Test(expected = IllegalStateException.class)
    public void testTIDAccessIndexBlock() throws IOException {
        final int numValues = 1024;

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            //TODO: Find a smarter way to access an index block
            tree.get(new TID(8, 0));
        }
    }

    //////////////////////////////FILTER SCAN////////////////////////////////

    @Test
    public void testFilterScan() throws IOException {
        final int numValues = 1024;

        final Predicate<Square> pred = s -> s.squareValue <= 16;

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 5;
            Assert.assertEquals(5, results.size());
            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(i, results.get(i).value);
            }

        }
    }

    @Test
    public void testFilterScanKeyRangeCovered() throws IOException {
        final Range<Long> keyRange = new Range<>(-5L, 10L, true, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanKeyRangeStartMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(2L, 10L, true, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanKeyRangeEndMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(0L, 2L, true, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanKeyRangeStartAndEndMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(1L, 3L, true, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanOutOfRangeLeft() throws IOException {
        final Range<Long> keyRange = new Range<>(-10L, -5L, true, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanOutOfRangeRight() throws IOException {
        final Range<Long> keyRange = new Range<>(4L, 25L, false, true);
        testScanFilter(keyRange);
    }

    @Test
    public void testFilterScanOverlapRight() throws IOException {
        final Range<Long> keyRange = new Range<>(2L, 25L, true, true);
        testScanFilter(keyRange);
    }

    private void testScanFilter(Range<Long> keyRange) throws IOException {
        final int numValues = 1024;
        final Predicate<Square> pred = s -> s.squareValue <= 16;

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(keyRange, pred).open()) {
                fc.forEachRemaining(results::add);
            }

            long begin = Math.max(0L, keyRange.getLower() + (keyRange.isLowerInclusive() ? 0 : 1));
            long end = Math.min(4L, keyRange.getUpper() - (keyRange.isUpperInclusive() ? 0 : 1));

            final long numResults = Math.max(0L, end - begin + 1);
            Assert.assertEquals(numResults, results.size());

            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(begin + i, results.get(i).value);
            }

        }
    }

    //////////////////////////////FILTER LWINDEX////////////////////////////////

    @Test
    public void testFilterLWNoResultsLeaf() throws IOException {
        final int numValues = squaresPerLeaf - 1;

        final Predicate<Square> pred = s -> s.squareValue <= -1L;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= -1L).orElse(false);

        try (var tree = createTree(config)) {

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 0;
            Assert.assertEquals(numResults, results.size());
        }
    }

    @Test
    public void testFilterLWNoResults() throws IOException {
        final int numValues = 1024;

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= -1L).orElse(false);

        try (var tree = createTree(config)) {

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 0;
            Assert.assertEquals(numResults, results.size());
        }
    }

    @Test
    public void testFilterLWEmpty() throws IOException {

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        try (var tree = createTree(config)) {
            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 0;
            Assert.assertEquals(numResults, results.size());
        }
    }

    @Test
    public void testFilterLWEmptyKeyRange() throws IOException {

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        final Range<Long> kr = new Range<>(Long.MIN_VALUE, Long.MAX_VALUE, true, true);

        try (var tree = createTree(config)) {
            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(kr, pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 0;
            Assert.assertEquals(numResults, results.size());
        }
    }

    @Test
    public void testFilterLWLeaf() throws IOException {
        final int numValues = squaresPerLeaf - 1;

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        try (var tree = createTree(config)) {

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 5;
            Assert.assertEquals(numResults, results.size());
            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(i, results.get(i).value);
            }
        }
    }

    @Test
    public void testFilterLWLeafKeyRange() throws IOException {
        final int numValues = squaresPerLeaf - 1;

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        final Range<Long> kr = new Range<>(1L, Long.MAX_VALUE, true, true);

        try (var tree = createTree(config)) {

            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(kr, pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 4;
            Assert.assertEquals(numResults, results.size());
            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(i + kr.getLower(), results.get(i).value);
            }
        }
    }

    @Test
    public void testFilterLWIndex() throws IOException {
        final int numValues = 1024;

        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = 5;
            Assert.assertEquals(numResults, results.size());
            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(i, results.get(i).value);
            }
        }
    }

    @Test
    public void testFilterLWIndexLarge() throws IOException {
        final int numValues = 1024;

        final Predicate<Square> pred = s -> s.squareValue <= (squaresPerLeaf * 3L) * (squaresPerLeaf * 3L);
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= (squaresPerLeaf * 3L) * (squaresPerLeaf * 3L)).orElse(false);

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            final int numResults = squaresPerLeaf * 3 + 1;
            Assert.assertEquals(numResults, results.size());
            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(i, results.get(i).value);
            }
        }
    }

    @Test
    public void testFilterLWIndexKeyRangeCovered() throws IOException {
        final Range<Long> keyRange = new Range<>(-5L, 10L, true, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexKeyRangeStartMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(2L, 10L, true, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexKeyRangeEndMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(0L, 2L, true, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexKeyRangeStartAndEndMissing() throws IOException {
        final Range<Long> keyRange = new Range<>(1L, 3L, true, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexOutOfRangeLeft() throws IOException {
        final Range<Long> keyRange = new Range<>(-10L, -5L, true, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexOutOfRangeRight() throws IOException {
        final Range<Long> keyRange = new Range<>(4L, 25L, false, true);
        testLWIndexFilter(keyRange);
    }

    @Test
    public void testFilterLWIndexOverlapRight() throws IOException {
        final Range<Long> keyRange = new Range<>(2L, 25L, true, true);
        testLWIndexFilter(keyRange);
    }

    private void testLWIndexFilter(Range<Long> keyRange) throws IOException {
        final int numValues = 1024;
        final Predicate<Square> pred = s -> s.squareValue <= 16;
        final Predicate<AggregationValues<Square>> treePred = av -> av.getAggregationValue(persistentAggregate)
                .map(x -> x <= 16L).orElse(false);

        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            List<Square> results = new ArrayList<>();

            try (var fc = tree.filter(keyRange, pred, treePred).open()) {
                fc.forEachRemaining(results::add);
            }

            long begin = Math.max(0L, keyRange.getLower() + (keyRange.isLowerInclusive() ? 0 : 1));
            long end = Math.min(4L, keyRange.getUpper() - (keyRange.isUpperInclusive() ? 0 : 1));

            final long numResults = Math.max(0L, end - begin + 1);
            Assert.assertEquals(numResults, results.size());

            for (int i = 0; i < numResults; i++) {
                Assert.assertEquals(begin + i, results.get(i).value);
            }
        }
    }

    //////////////////////////////OUT OF ORDER QUERIES LWINDEX////////////////////////////////


    @Test
    public void testOutOfOrderScan() throws IOException {
        final int numValues = 1024;
        final int oooValues = 128;

        TestCallback<Square> callback = new TestCallback<>();

        try (var tree = createTree(config, callback)) {
            insertOutOfOrder(tree, numValues, oooValues);

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            // Scratch range left
            try (var all = tree.scan(new Range<>(256L, 512L, true, true)).open()) {
                int i = 256;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(513L, i);
            }

            // Scratch range right
            try (var all = tree.scan(new Range<>(512L, 768L, true, true)).open()) {
                int i = 512;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(769L, i);
            }

            // OOO only
            try (var all = tree.scan(new Range<>(470L, 550L, true, true)).open()) {
                int i = 470;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(551L, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }

        // Re-Open
        try (var tree = createTree(config, callback)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            // Scratch range left
            try (var all = tree.scan(new Range<>(256L, 512L, true, true)).open()) {
                int i = 256;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(513L, i);
            }

            // Scratch range right
            try (var all = tree.scan(new Range<>(512L, 768L, true, true)).open()) {
                int i = 512;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(769L, i);
            }

            // OOO only
            try (var all = tree.scan(new Range<>(470L, 550L, true, true)).open()) {
                int i = 470;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(551L, i);
            }
            validateAggregate(tree, persistentAggregate);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOutOfOrderFilter() throws IOException {
        final int numValues = 1024;
        final int oooValues = 128;

        TestCallback<Square> callback = new TestCallback<>();

        try (var tree = createTree(config, callback)) {
            insertOutOfOrder(tree, numValues, oooValues);

            // Scratch range left
            try (var all = tree.filter(v -> v.value >= 256 && v.value <= 512).open()) {
                int i = 256;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(513L, i);
            }

            // Scratch range right
            try (var all = tree.filter(v -> v.value >= 512L && v.value <= 768L).open()) {
                int i = 512;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(769L, i);
            }

            // OOO only
            try (var all = tree.filter(v -> v.value >= 470L && v.value <= 550L).open()) {
                int i = 470;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(551L, i);
            }
            validateCallback(tree, callback);
        }

        // Re-Open
        try (var tree = createTree(config, callback)) {
            // Scratch range left
            try (var all = tree.filter(v -> v.value >= 256 && v.value <= 512).open()) {
                int i = 256;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(513L, i);
            }

            // Scratch range right
            try (var all = tree.filter(v -> v.value >= 512L && v.value <= 768L).open()) {
                int i = 512;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(769L, i);
            }

            // OOO only
            try (var all = tree.filter(v -> v.value >= 470L && v.value <= 550L).open()) {
                int i = 470;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i++;
                }
                Assert.assertEquals(551L, i);
            }
            validateCallback(tree, callback);

        }
    }

    @Test
    public void testOutOfOrderMaterializedAggregates() throws IOException {
        testOutOfOrderAggregates(persistentAggregate);
    }

    @Test
    public void testOutOfOrderTransientAggregates() throws IOException {
        testOutOfOrderAggregates(transientAggregate);
    }

    private <M, O> void testOutOfOrderAggregates(Aggregate<Square, M, O> agg) throws IOException {
        final int numValues = 1024;
        final int oooValues = 128;

        try (var tree = createTree(config)) {
            insertOutOfOrder(tree, numValues, oooValues);

            // Scratch range left
            validateAggregate(tree, agg, new Range<>(256L, 512L, true, true));
            // Scratch range right
            validateAggregate(tree, agg, new Range<>(512L, 768L, true, true));
            // OOO only
            validateAggregate(tree, agg, new Range<>(470L, 550L, true, true));
        }

        // Re-Open
        try (var tree = createTree(config)) {
            // Scratch range left
            validateAggregate(tree, agg, new Range<>(256L, 512L, true, true));
            // Scratch range right
            validateAggregate(tree, agg, new Range<>(512L, 768L, true, true));
            // OOO only
            validateAggregate(tree, agg, new Range<>(470L, 550L, true, true));
        }
    }

    private void insertOutOfOrder(AbstractTABPlusTree<Long, Square> tree, int totalCount, int outOfOrderCount)
            throws IOException {
        assert totalCount - outOfOrderCount > 2;
        final int upper = (totalCount - outOfOrderCount) / 2;

        for (long i = 0; i < upper; i++) {
            doInsert(tree, new Square(i));
        }

        for (long i = upper + outOfOrderCount; i < totalCount; i++) {
            doInsert(tree, new Square(i));
        }

        for (long i = upper; i < upper + outOfOrderCount; i++) {
            tree.insert(new Square(i));
        }
    }

    //////////////////////////////OUT OF ORDER MERGING////////////////////////////////

//	@Test
//	public void testOutOfOrderInsertMerge() throws IOException {
//		try (var tree = createTree(config)) {
//			insertOutOfOrder(tree, 1024, outOfOrderSize+1);
//		}
//	}

    @Test
    public void testOutOfOrderMergeNoSplitWOFlank() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            doInsert(tree, new Square(0));

            // GAP
            for (int i = 2; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            // Insert ooo
            tree.insert(new Square(1));

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }

        oooReopen(numValues, callback);
    }

    @Test
    public void testOutOfOrderMergeSplitWOFlank() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            doInsert(tree, new Square(0));

            // GAP
            for (int i = squaresPerLeaf; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            // Insert ooo
            List<Square> elems = new ArrayList<>();

            for (int i = 1; i < squaresPerLeaf; i++) {
                elems.add(new Square(i));
            }

            if (orderedBulkInsert)
                tree.insert(elems.iterator(), true);
            else {
                Collections.shuffle(elems);
                tree.insert(elems.iterator(), false);
            }

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }

        oooReopen(numValues, callback);
    }

    @Test
    public void testOutOfOrderMergeNoSplitInFlank() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < numValues - 2; i++)
                doInsert(tree, new Square(i));

            // GAP
            for (int i = numValues - 1; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }

            // Insert ooo
            tree.insert(new Square(numValues - 2));

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }

        oooReopen(numValues, callback);
    }

    @Test
    public void testOutOfOrderMergeSplitInFlank() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 0; i < numValues - 10; i++)
                doInsert(tree, new Square(i));

            // GAP
            for (int i = numValues - 1; i < numValues; i++) {
                doInsert(tree, new Square(i));
            }


            List<Square> elems = new ArrayList<>();

            for (int i = numValues - 10; i < numValues - 1; i++) {
                elems.add(new Square(i));
            }

            if (orderedBulkInsert)
                tree.insert(elems.iterator(), true);
            else {
                Collections.shuffle(elems);
                tree.insert(elems.iterator(), false);
            }

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }
        oooReopen(numValues, callback);
    }

    @Test
    public void testOutOfOrderGrow() throws IOException {
        final int numValues = squaresPerLeaf + 1;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            for (int i = 1; i < numValues; i++)
                doInsert(tree, new Square(i));

            // Insert ooo
            tree.insert(new Square(0));

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }
        oooReopen(numValues, callback);
    }

    private void oooReopen(int numValues, TestCallback<Square> callback) throws IOException {
        // Re-Open
        try (var tree = createTree(config, callback)) {
            validateLinear(tree, numValues);

            // Insert more
            for (int i = numValues; i < 2 * numValues; i++) {
                doInsert(tree, new Square(i));
            }
            validateLinear(tree, 2 * numValues);
            validateCallback(tree, callback);
        }

        // Re-Open
        try (var tree = createTree(config, callback)) {
            validateLinear(tree, 2 * numValues);
            validateCallback(tree, callback);
        }
    }

    private <K extends Comparable<K>, V> void validateCallback(AbstractTABPlusTree<K, V> tree, TestCallback<V> cb) throws IOException {
        for (var e : cb.mappings.entrySet()) {
            TID tid = e.getValue();
            Assert.assertEquals(e.getKey(), tree.get(tid).orElseThrow());
        }
    }

    private void validateLinear(AbstractTABPlusTree<Long, Square> tree, int numValues)
            throws IllegalStateException, IOException {
        try (var all = tree.scan().open()) {
            int i = 0;
            while (all.hasNext()) {
                var check = all.next();
                Assert.assertEquals(i, check.value);
                Assert.assertEquals(i * i, check.squareValue);
                i++;
            }
            Assert.assertEquals(numValues, i);
        }
    }

    ////////////////////////////// BASIC VISITORS ////////////////////////////////
    @Test
    public void testForwardVisitor() throws IOException {
        final int numValues = 1024;

        final ArrayDeque<TreeIndexForwardVisitor.Navigate> ops = new ArrayDeque<>(List.of(TreeIndexForwardVisitor.Navigate.NEXT, TreeIndexForwardVisitor.Navigate.DOWN, TreeIndexForwardVisitor.Navigate.NEXT));
        final ArrayDeque<Range<Long>> ranges = new ArrayDeque<>();

        if (!useInsert) {
            ranges.addAll(List.of(
                    new Range<>(0L, 831L, true, true),
                    new Range<>(831L, 1023L, true, true),
                    new Range<>(831L, 935L, true, true),
                    new Range<>(935L, 1023L, true, true)
            ));
        } else {
            ranges.addAll(List.of(
                    new Range<>(0L, 198L, true, true),
                    new Range<>(198L, 398L, true, true),
                    new Range<>(198L, 238L, true, true),
                    new Range<>(238L, 278L, true, true)
            ));
        }

        var v = new TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Long, Square>, Long, Square, Square>() {
            @Override
            public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<Long, Square> ie, Mutable<Square> result) {
                Assert.assertEquals(ranges.pollFirst(), ie.getKeyRange());

                if (ops.isEmpty())
                    return Navigate.TERMINATE;

                return ops.pollFirst();
            }

            @Override
            public Navigate visitElement(Navigate move, Square square, Mutable<Square> result) {
                return ops.isEmpty() ? Navigate.TERMINATE : ops.pollFirst();
            }

            @Override
            public Navigate illegalMove(Navigate requested, Mutable<Square> result) {
                return Navigate.TERMINATE;
            }
        };


        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++)
                doInsert(tree, new Square(i));

            try (var c = tree.visitTree(v).open()) {
                while (c.hasNext())
                    c.next();
            }
        }

    }

    @Test
    public void testVisitor() throws IOException {
        final int numValues = 1024;

        final ArrayDeque<TreeIndexVisitor.Navigate> ops = new ArrayDeque<>(List.of(TreeIndexVisitor.Navigate.DOWN, TreeIndexVisitor.Navigate.NEXT, TreeIndexVisitor.Navigate.DOWN, TreeIndexVisitor.Navigate.NEXT));
        final ArrayDeque<Range<Long>> ranges = new ArrayDeque<>();
        if (!useInsert) {
            ranges.addAll(List.of(
                    new Range<>(0L, 1023L, true, true),
                    new Range<>(0L, 831L, true, true),
                    new Range<>(831L, 1023L, true, true),
                    new Range<>(831L, 935L, true, true),
                    new Range<>(935L, 1023L, true, true)
            ));
        } else {
            ranges.addAll(List.of(
                    new Range<>(0L, 1023L, true, true),
                    new Range<>(0L, 198L, true, true),
                    new Range<>(198L, 398L, true, true),
                    new Range<>(198L, 238L, true, true),
                    new Range<>(238L, 1023L, true, true)
            ));
        }

        var v = new TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Long, Square>, Square, Square>() {
            @Override
            public Navigate visitIndexEntry(Navigate move, AbstractTABPlusTree.TABPlusIndexEntry<Long, Square> ie, Mutable<Square> result) {
                if (ops.isEmpty())
                    return Navigate.TERMINATE;

                Assert.assertEquals(ranges.pollFirst(), ie.getKeyRange());
                return ops.pollFirst();
            }

            @Override
            public Navigate visitElement(Navigate move, Square square, Mutable<Square> result) {
                return ops.isEmpty() ? Navigate.TERMINATE : ops.pollFirst();
            }

            @Override
            public Navigate illegalMove(Navigate requested, Mutable<Square> result) {
                return Navigate.TERMINATE;
            }
        };


        try (var tree = createTree(config)) {
            for (int i = 0; i < numValues; i++)
                doInsert(tree, new Square(i));

            try (var c = tree.visitTree(v).open()) {
                while (c.hasNext())
                    c.next();
            }
        }

    }

    //////////////////////////////BULK INSERT////////////////////////////////

    @Test
    public void testOrderedBulkInsertIntoEmptyTree() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            tree.insert(IntStream.range(0, numValues).boxed().map(Square::new).iterator(), orderedBulkInsert);

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOrderedBulkInsertOutsideOfCurrentRange() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            tree.insert(new Square(0));
            tree.insert(new Square(1)); // [0, 1] + [2, 3, ..., numValues]
            tree.insert(IntStream.range(2, numValues).boxed().map(Square::new).iterator(), orderedBulkInsert);

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOrderedBulkInsertInsideOfCurrentRange() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            tree.insert(new Square(0));
            tree.insert(new Square(numValues - 1)); // [0, numValues] + [1, 2, ... numValues - 1]
            tree.insert(IntStream.range(1, numValues - 1).boxed().map(Square::new).iterator(), orderedBulkInsert);

            validateLinear(tree, numValues);
            validateCallback(tree, callback);
        }
    }

    @Test
    public void testOrderedBulkInsertInsideThenOutsideOfCurrentRange() throws IOException {
        final int numValues = 1024;
        TestCallback<Square> callback = new TestCallback<>();
        try (var tree = createTree(config, callback)) {
            tree.insert(new Square(0));
            tree.insert(new Square(numValues - 1)); // [0, numValues] + [1, 2, ... numValues - 1]
            tree.insert(IntStream.range(1, numValues - 1).boxed().map(Square::new).iterator(), orderedBulkInsert);
            tree.insert(IntStream.range(numValues, numValues * 2).boxed().map(Square::new).iterator(), orderedBulkInsert);

            validateLinear(tree, numValues * 2);
            validateCallback(tree, callback);
        }
    }

	@Test
	public void testBulkInsertWithDuplicateKeys() throws IOException {
		final TABPlusConfig<Long, TABPlusTestUtil.Pair> config = new TABPlusConfig<>(
				new TABPlusIndexValueDescription<>(TABPlusTestUtil.Pair::getA, new LongSerializer(), new TABPlusTestUtil.PairSerializer(), AggregationConfig.emptyConfig()),
				dir,
				name,
				new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN),
				blockSize,
				bufferSize,
				spare
		);
		final int numValues = 1000;
		final int sameKey = 100;
		final TestCallback<TABPlusTestUtil.Pair> callback = new TestCallback<>();
		try (var tree = createTree(config, callback)) {
			List<Long> keys = LongStream.range(0, numValues).boxed().collect(Collectors.toList());
			tree.insert(keys.stream().map(k -> new TABPlusTestUtil.Pair(k / sameKey, k)).iterator(), orderedBulkInsert);
			Assert.assertEquals(numValues, countTreeEntries(tree));
			long lastKey = -1;
			int count = 0;
			try (var scan = tree.scan().open()) {
				while (scan.hasNext()) {
					var n = scan.next();
					++count;
					if (n.getA() > lastKey) {
						if (lastKey != -1) Assert.assertEquals(sameKey, count);
						count = 0;
						lastKey = n.getA();
					}
					Assert.assertEquals(lastKey, n.getA());
				}
			}
		}
	}

	@Test
	public void testRepeatedBulkInsertWithDuplicateKeys() throws IOException {
		if (orderedBulkInsert) {
			final int sameKeys = 100;
			final int numValues = 10000;
			final int iterations = 5;
			try (var tree = createTree(config)) {
				for (int i = 0; i < iterations; ++i) {
					Iterator<Square> iterator = IntStream.range(0, numValues).map(n -> n / sameKeys).boxed().map(Square::new).iterator();
					tree.insert(iterator, orderedBulkInsert);
				}
				try (var scan = tree.scan().open()) {
					long maxKey = -1;
					while (scan.hasNext()) {
						long nextKey = scan.next().value;
						if (nextKey > maxKey) maxKey = nextKey;
						Assert.assertEquals(maxKey, nextKey);
					}
				}
			}
		}
	}

	@Test
	public void testOrderedBulkInsertRootNodeOverflow() throws IOException {
		final TABPlusConfig<Long, TABPlusTestUtil.Pair> config = new TABPlusConfig<>(
				new TABPlusIndexValueDescription<>(TABPlusTestUtil.Pair::getA, new LongSerializer(), new TABPlusTestUtil.PairSerializer(), AggregationConfig.emptyConfig()),
				dir,
				name,
				new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN),
				blockSize,
				bufferSize,
				spare
		);
		final int numValues = 1000;
		final TestCallback<TABPlusTestUtil.Pair> callback = new TestCallback<>();
		try (var tree = createTree(config, callback)) {
			tree.insert(new TABPlusTestUtil.Pair(0, 0));
			tree.insert(new TABPlusTestUtil.Pair(numValues, 0));

			List<Long> keys = LongStream.range(1, numValues).boxed().collect(Collectors.toList());
			tree.insert(keys.stream().map(k -> new TABPlusTestUtil.Pair(k, k)).iterator(), orderedBulkInsert);

			for (long l : keys) {
				Assert.assertTrue(tree.getFirst(l).isPresent());
			}
		}
	}

	private int countTreeEntries(AbstractTABPlusTree<?, ?> tree) throws IOException {
		int count = 0;
		try (var scan = tree.scan().open()) {
			while (scan.hasNext()) {
				scan.next();
				++count;
			}
		}
		return count;
	}
}
