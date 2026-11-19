package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.SkipListIndexValueDescription;
import de.umr.chronicledb.index.skiplist.pages.SkipListPage;
import de.umr.chronicledb.index.tabplus.TABPlusTestUtil;
import de.umr.chronicledb.index.util.TestUtil;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;


public abstract class AbstractFrugalSkipListTest {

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


    private final Path dir = TestUtil.TEST_ROOT_DIR
            .resolve("frugalSkipList");

    private final String name = "test";

    private final int blockSize = 256;

    private final int bufferSize = 100;

    private final float spare = 0.1f;

    private final SkipListConfig<Long, TABPlusTestUtil.Square> config;

    private final SkipListConfig<Long, TABPlusTestUtil.SquareWNull> nullableConfig;

    private final SkipListIndexValueDescription<Long, TABPlusTestUtil.Square> squareDescription;

    private final SkipListIndexValueDescription<Long, TABPlusTestUtil.SquareWNull> nullableDescription;

    private final int squaresPerLeaf;

    private final int nullableSquaresPerLeaf;


    public AbstractFrugalSkipListTest() {

        this.squareDescription = new SkipListIndexValueDescription<>(sq -> sq.value, new LongSerializer(),
                new TABPlusTestUtil.SquareSerializer(), bb -> bb.getLong(bb.position()));

        this.nullableDescription = new SkipListIndexValueDescription<>(sq -> sq.value, new LongSerializer(),
                new TABPlusTestUtil.SquareWNullSerializer(), bb -> bb.getLong(bb.position()));

        BlockFactory blockFactory = new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN);

        this.config = new SkipListConfig<>(squareDescription, dir, name, blockFactory, blockSize, bufferSize,
                spare);

        this.nullableConfig = new SkipListConfig<>(nullableDescription, dir, name, blockFactory, blockSize,
                bufferSize, spare);

        {
            SkipListPage<Long, TABPlusTestUtil.Square> lp = AbstractFrugalSkipList
                    .newPage(OptionalLong.empty(), config);

            TABPlusTestUtil.Square test = new TABPlusTestUtil.Square(3);
            while (lp.append(test, squareDescription, null, null).isPresent()) {
            }
            this.squaresPerLeaf = lp.getEntryCount();
        }

        {
            SkipListPage<Long, TABPlusTestUtil.SquareWNull> lp = AbstractFrugalSkipList
                    .newPage(OptionalLong.empty(), nullableConfig);
            TABPlusTestUtil.SquareWNull test = new TABPlusTestUtil.SquareWNull(3, false);

            while (lp.append(test, nullableDescription, null, null).isPresent()) {
            }

            this.nullableSquaresPerLeaf = lp.getEntryCount();
        }

    }

    private <Key extends Comparable<Key>, Value> AbstractFrugalSkipList<Key, Value> createSkipList(
            SkipListConfig<Key, Value> config) throws IOException {
        return createSkipList(config, IndexModificationCallback.noopCallback());
    }


    //todo test with callbacks
    protected abstract <Key extends Comparable<Key>, Value> AbstractFrugalSkipList<Key, Value> createSkipList(
            SkipListConfig<Key, Value> config, IndexModificationCallback<Value> callback) throws IOException;

    @Before
    public void setUp() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @After
    public void tearDown() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @Test
    public void testInsert() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            final int numValues = 20;

            for (int i = 0; i < numValues; i++) {
                skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
            }
        }
    }


    @Test
    public void testInsertTwoTimeSeries() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            final int numValues = 20;

            for (int i = 0; i < numValues; i++) {
                skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
            }

            skipList.initialize("test2");

            for (int i = numValues; i < 2 * numValues; i++) {
                skipList.append("test2", new TABPlusTestUtil.Square(i));
            }

        }
    }

    @Test
    public void testScanBackward() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            final int numValues = 30;

            for (int i = 0; i < numValues; i++) {
                skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
            }

            System.out.println("Reading list");

            try (Cursor<TABPlusTestUtil.Square> all = skipList.scan(config.getName()).open()) {
                int i = numValues - 1;
                while (all.hasNext()) {
                    var check = all.next();
                    System.out.println("check : " + check + " : i : " + i);

                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i--;
                }
//                System.out.println("check : "+ check);
                Assert.assertEquals(-1, i);
            }
        }
    }


    @Test
    public void testScanBackwardTwoTimeSeries() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());

            final int numValues = 5;

            for (int i = 0; i < numValues; i++) {
                skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
            }

            skipList.initialize("test2");

            for (int i = numValues; i < 2 * numValues; i++) {
                skipList.append("test2", new TABPlusTestUtil.Square(i));
            }

            System.out.println("Reading list");

            try (Cursor<TABPlusTestUtil.Square> all = skipList.scan(config.getName()).open()) {
                int i = numValues - 1;
                while (all.hasNext()) {
                    var check = all.next();
                    System.out.println("check : " + check + " : i : " + i);

                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i--;
                }
//                System.out.println("check : "+ check);
                Assert.assertEquals(-1, i);
            }

            try (Cursor<TABPlusTestUtil.Square> all = skipList.scan("test2").open()) {
                int i =  (2 * numValues) - 1;
                while (all.hasNext()) {
                    var check = all.next();
                    System.out.println("check : " + check + " : i : " + i);

                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i--;
                }
//                System.out.println("check : "+ check);
                Assert.assertEquals(numValues - 1, i);
            }
        }
    }

    @Test
    public void testScanBackwardTwoTimeSeriesShuffled() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            skipList.initialize("test2");


            final int numValues = 20;

            for (int i = 0; i < numValues; i++) {
                if (i % 2 == 0)
                    skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
                else
                    skipList.append("test2", new TABPlusTestUtil.Square(i));
            }

            System.out.println("Reading list");

            try (Cursor<TABPlusTestUtil.Square> all = skipList.scan(config.getName()).open()) {
                int i = numValues - 2;
                while (all.hasNext()) {
                    var check = all.next();
                    System.out.println("check : " + check + " : i : " + i);

                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i-=2;
                }
//                System.out.println("check : "+ check);

                Assert.assertEquals(-2, i);
            }

            try (Cursor<TABPlusTestUtil.Square> all = skipList.scan("test2").open()) {
                int i = numValues - 1;
                while (all.hasNext()) {
                    var check = all.next();
                    System.out.println("check : " + check + " : i : " + i);

                    Assert.assertEquals(i, check.value);
                    Assert.assertEquals(i * i, check.squareValue);
                    i-=2;
                }
//                System.out.println("check : "+ check);
                Assert.assertEquals(-1, i);
            }
        }
    }

    /**
     * Checks that a range query reports exactly the events of the stream that fall into
     * the range, newest first.
     *
     * @param skipList      The list to query.
     * @param stream        The stream to query.
     * @param keysAscending The keys appended to that stream, in append order.
     * @param range         The range to query.
     */
    private void assertRangeQuery(AbstractFrugalSkipList<Long, TABPlusTestUtil.Square> skipList, String stream,
                                  List<Long> keysAscending, Range<Long> range) throws IOException {

        List<Long> expected = new ArrayList<>();
        for (int i = keysAscending.size() - 1; i >= 0; i--) {
            if (range.contains(keysAscending.get(i)))
                expected.add(keysAscending.get(i));
        }

        List<Long> actual = new ArrayList<>();
        try (Cursor<TABPlusTestUtil.Square> c = skipList.filter(stream, range, x -> true).open()) {
            while (c.hasNext())
                actual.add(c.next().value);
        }

        Assert.assertEquals(String.format("Wrong result for range [%s, %s] on stream \"%s\"",
                range.getLower(), range.getUpper(), stream), expected, actual);
    }

    private static List<Long> append(AbstractFrugalSkipList<Long, TABPlusTestUtil.Square> skipList, String stream,
                                     long from, long toExclusive, long step) throws IOException {
        List<Long> keys = new ArrayList<>();
        for (long i = from; i < toExclusive; i += step) {
            skipList.append(stream, new TABPlusTestUtil.Square(i));
            keys.add(i);
        }
        return keys;
    }

    /**
     * Every closed sub range of a densely populated stream must be reported completely. This
     * covers the case where a frugal pointer jumps clean across the queried range: the
     * descent has to refuse that jump and narrow the gap instead of giving up.
     */
    @Test
    public void testFilterAllClosedSubRanges() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());

            final int numValues = 150;
            List<Long> keys = append(skipList, config.getName(), 0, numValues, 1);

            for (long lower = 0; lower < numValues; lower++) {
                for (long upper = lower; upper < numValues; upper++) {
                    assertRangeQuery(skipList, config.getName(), keys,
                            new Range<>(lower, upper, true, true));
                }
            }
        }
    }

    /**
     * The bounds of a query rarely coincide with an existing key. Only even keys are
     * appended, so no odd bound can ever be hit exactly by the descent.
     */
    @Test
    public void testFilterBoundsBetweenEvents() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());

            final int numValues = 200;
            List<Long> keys = append(skipList, config.getName(), 0, numValues, 2);

            for (long lower = 1; lower < numValues; lower += 2) {
                for (long upper = lower; upper < numValues; upper += 2) {
                    assertRangeQuery(skipList, config.getName(), keys,
                            new Range<>(lower, upper, true, true));
                }
            }
        }
    }

    /**
     * Exclusive bounds must be honoured on both ends.
     */
    @Test
    public void testFilterExclusiveBounds() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());

            final int numValues = 100;
            List<Long> keys = append(skipList, config.getName(), 0, numValues, 1);

            for (long lower = 0; lower < numValues - 1; lower++) {
                for (long upper = lower + 1; upper < numValues; upper++) {
                    assertRangeQuery(skipList, config.getName(), keys, new Range<>(lower, upper, true, true));
                }
            }
        }
    }

    /**
     * Ranges that do not overlap the stream at all, and ranges that cover it completely.
     */
    @Test
    public void testFilterRangesOutsideStream() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());

            List<Long> keys = append(skipList, config.getName(), 100, 200, 1);

            assertRangeQuery(skipList, config.getName(), keys, new Range<>(0L, 50L, true, true));
            assertRangeQuery(skipList, config.getName(), keys, new Range<>(0L, 99L, true, true));
            assertRangeQuery(skipList, config.getName(), keys, new Range<>(500L, 900L, true, true));
            assertRangeQuery(skipList, config.getName(), keys, new Range<>(199L, 900L, true, true));
            assertRangeQuery(skipList, config.getName(), keys, new Range<>(0L, 900L, true, true));
        }
    }

    /**
     * With more than one stream the head of a stream is usually older than the global
     * maximum key, so a range reaching beyond that head must still start at the head
     * instead of descending away from it.
     */
    @Test
    public void testFilterTwoTimeSeriesShuffled() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            skipList.initialize("test2");

            final int numValues = 120;
            List<Long> keysA = new ArrayList<>();
            List<Long> keysB = new ArrayList<>();

            for (long i = 0; i < numValues; i++) {
                if (i % 3 == 0) {
                    skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
                    keysA.add(i);
                } else {
                    skipList.append("test2", new TABPlusTestUtil.Square(i));
                    keysB.add(i);
                }
            }

            // stream "test" ends at key 117, "test2" at 119; both are queried past their head
            for (long lower = 0; lower < numValues; lower += 7) {
                for (long upper = lower; upper < numValues + 20; upper += 5) {
                    assertRangeQuery(skipList, config.getName(), keysA, new Range<>(lower, upper, true, true));
                    assertRangeQuery(skipList, "test2", keysB, new Range<>(lower, upper, true, true));
                }
            }
        }
    }

    /**
     * A full scan of a stream must not be affected by the global key range spanning other
     * streams.
     */
    @Test
    public void testScanIsCompleteWithSecondStream() throws IOException {
        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            skipList.initialize("test2");

            List<Long> keys = append(skipList, config.getName(), 0, 50, 1);
            append(skipList, "test2", 50, 100, 1);

            List<Long> actual = new ArrayList<>();
            try (Cursor<TABPlusTestUtil.Square> c = skipList.scan(config.getName()).open()) {
                while (c.hasNext())
                    actual.add(c.next().value);
            }

            List<Long> expected = new ArrayList<>(keys);
            java.util.Collections.reverse(expected);
            Assert.assertEquals(expected, actual);
        }
    }

    @Test
    public void evalInsert() throws IOException {
        System.out.println("========================================================");

        try (var skipList = createSkipList(config)) {
            skipList.initialize(config.getName());
            final int numValues = 20;

            System.out.print("Warming up... ");
            long time = -System.currentTimeMillis();
            for (int i = 0; i < numValues; i++) {
                skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
            }
            time += System.currentTimeMillis();
            System.out.println(" DONE (" + time + " ms)");
            IOUtil.deleteDirectoryRecursively(dir);

        }

        {
            System.out.print("Measuring... ");
            try (var skipList = createSkipList(config)) {
                skipList.initialize(config.getName());
                final int numValues = 1_000_000;

                long time = -System.currentTimeMillis();
                for (int i = 0; i < numValues; i++) {
                    skipList.append(config.getName(), new TABPlusTestUtil.Square(i));
                }
                time += System.currentTimeMillis();

                double sizeMiB = getFileSize(dir, name) / 1024.0 / 1024;

                double rate = sizeMiB / (time / 1000.0);


                System.out.println(" Done!");
                System.out.println(" Event count   : " + numValues);
                System.out.println(" Ingestion Time: " + time + " ms");
                System.out.println(" Ingestion Rate: " + (1000.0 * numValues / time) + " events/s");
                System.out.println(" Write Rate    : " + rate + " MiB/s");


                System.out.println("Reading list");

                time = -System.currentTimeMillis();

                try (Cursor<TABPlusTestUtil.Square> all = skipList.scan(config.getName()).open()) {
                    int i = 0;
                    while (all.hasNext()) {
                        var check = all.next();
//                        System.out.println("check : " + check + " : i : " + i);
//
//                        Assert.assertEquals(i, check.value);
//                        Assert.assertEquals(i * i, check.squareValue);
                        i++;
                    }
//                System.out.println("check : "+ check);
//                    Assert.assertEquals(numValues, i);
                }

                time += System.currentTimeMillis();

                System.out.println(" Scan Time: " + time + " ms");

                IOUtil.deleteDirectoryRecursively(dir);

            }
        }
        System.out.println("========================================================");

    }

    private static long getFileSize(Path basePath, String name) throws IOException {
        return Files.find(basePath, 1, (p, a) ->
                p.getFileName().toString().startsWith(name + ".")
        ).map(p -> {
            try {
                return Files.size(p);
            } catch (IOException ioException) {
                return 0L;
            }
        }).reduce(0L, (x, y) -> x + y);
    }
}