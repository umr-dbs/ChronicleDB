package de.umr.chronicledb.index.bplus.base;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.bplus.BPlusConfig;
import de.umr.chronicledb.index.bplus.BPlusIndexValueDescription;
import de.umr.chronicledb.index.bplus.pages.BPlusPageSerializer;
import de.umr.chronicledb.index.util.TestUtil;
import de.umr.chronicledb.io.raw.impl.ByteBufferBlockFactory;
import de.umr.chronicledb.io.util.IOUtil;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.LongStream;

public abstract class AbstractBPlusTreeTest {

    private static final FixedSizeSerializer<KeyValue<Long, Long>> SERIALIZER = new FixedSizeSerializer<>() {
        @Override
        public int getSerializedSize() {
            return 2 * LongSerializer.INSTANCE.getSerializedSize();
        }

        @Override
        public void serialize(KeyValue<Long, Long> value, ByteBuffer target) throws BufferOverflowException {
            LongSerializer.INSTANCE.serialize(value.getKey(), target);
            LongSerializer.INSTANCE.serialize(value.getValue(), target);
        }

        @Override
        public KeyValue<Long, Long> deserialize(ByteBuffer src) throws BufferUnderflowException {
            return new KeyValue<>(LongSerializer.INSTANCE.deserialize(src), LongSerializer.INSTANCE.deserialize(src));
        }
    };

    private static final Path dir = TestUtil.TEST_ROOT_DIR.resolve("bPlusTree");

    private static final String name = "test";

    private static final int blockSize = 256;

    private static final int bufferSize = 100;

    private final BPlusConfig<Long, KeyValue<Long, Long>> config;

    private final int maxValuesPerLeaf;

    public AbstractBPlusTreeTest() {

        var desc = new BPlusIndexValueDescription<>(
            KeyValue::getKey,
            LongSerializer.INSTANCE,
            SERIALIZER
        );

        config = new BPlusConfig<>(desc,dir,name,
                new ByteBufferBlockFactory(false, ByteOrder.BIG_ENDIAN),
                blockSize,
                bufferSize);

        this.maxValuesPerLeaf = (config.getBlockSize() - BPlusPageSerializer.PAGE_HEADER_SIZE) / SERIALIZER.getSerializedSize();
    }

    protected abstract <Key extends Comparable<Key>, Value> AbstractBPlusTree<Key,Value> createTree(BPlusConfig<Key, Value> config) throws IOException;


    @Before
    public void setUp() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @After
    public void tearDown() throws Exception {
        IOUtil.deleteDirectoryRecursively(dir);
    }

    @Test(expected = IllegalStateException.class)
    public void testInsertClosed() throws IOException {
        try (var tree = createTree(config)) {
            tree.close();
            tree.insert(new KeyValue<>(1L,1L));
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

    @Test
    public void testBulkInsert() throws IOException {
        final int numValues = 1_000_000;
        try (var tree = createTree(config)) {
            var values = LongStream.range(0, numValues).mapToObj(l -> new KeyValue<>(l, l)).iterator();
            tree.insert(values, true);

            for (long i = 0; i < numValues; ++i) {
                Assert.assertEquals(new KeyValue<>(i, i), tree.getFirst(i).orElseThrow());
            }
        }
    }

    @Test
    public void testSmallInserts() throws IOException {
        final int numValues = 6;

        try (var tree = createTree(config)) {

            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        // Re-open
        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }

    @Test
    public void testInsert() throws IOException {
        final int numValues = 500;

        try (var tree = createTree(config)) {

            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        // Re-open
        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }

    @Test
    public void testUpdateUnique() throws IOException {
        final int numValues = 500;

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            // Update Key = 0
            tree.updateAll( new KeyValue<>(0L, -5L) );

            Assert.assertEquals(-5L, tree.getFirst(0L).orElseThrow().getValue().longValue());
        }

        // Re-open
        try (var tree = createTree(config)) {
            Assert.assertEquals(-5L, tree.getFirst(0L).orElseThrow().getValue().longValue());
        }
    }

    @Test
    public void testRemoveUnique() throws IOException {
        final int numValues = 500;
        long middleRemoveKey = numValues / 2;

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            var kr = tree.getKeyRange().orElseThrow();

            // Update Key = 0
            tree.removeAll(kr.getLower() );
            tree.removeAll(kr.getUpper() );

            Assert.assertFalse( tree.getFirst(kr.getLower()).isPresent() );
            Assert.assertFalse( tree.getFirst(kr.getUpper()).isPresent() );

            var kr2 = tree.getKeyRange().orElseThrow();
            Assert.assertFalse( kr2.contains(kr.getLower()) );
            Assert.assertFalse( kr2.contains(kr.getUpper()) );


            try (var all = tree.scan().open()) {
                int i = 1;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues-1, i);
            }

            long key = numValues / 2;
            tree.removeAll( key );

            // Key range not modified
            var nr = tree.getKeyRange().orElseThrow();
            Assert.assertEquals(nr, kr2);

            try (var all = tree.scan().open()) {
                long i = 1;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                    if ( i==key )
                        i++;
                }
                Assert.assertEquals(numValues-1, i);
            }
        }

        // Re-open
        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                long i = 1;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                    if ( i==middleRemoveKey )
                        i++;
                }
                Assert.assertEquals(numValues-1, i);
            }
        }
    }


    @Test
    public void testDeleteTillEmptyLeaf() throws IOException {
        long numValues = maxValuesPerLeaf;
        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(i, i * i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            for ( long i = 0; i < numValues; i++ ) {
                tree.removeAll(i);
            }

            Assert.assertFalse(tree.getKeyRange().isPresent());
            try (var all = tree.scan().open()) {
                Assert.assertFalse(all.hasNext());
            }
        }

        try (var tree = createTree(config)) {
            Assert.assertFalse(tree.getKeyRange().isPresent());
            try (var all = tree.scan().open()) {
                Assert.assertFalse(all.hasNext());
            }
        }
    }

    @Test
    public void testDeleteEmptyMultipleLevels() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;
        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(i, i * i));
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            for ( long i = 0; i < numValues; i++ ) {
                tree.removeAll(i);
            }

            Assert.assertFalse(tree.getKeyRange().isPresent());
            try (var all = tree.scan().open()) {
                Assert.assertFalse(all.hasNext());
            }

        }

        try (var tree = createTree(config)) {
            Assert.assertFalse(tree.getKeyRange().isPresent());
            try (var all = tree.scan().open()) {
                Assert.assertFalse(all.hasNext());
            }
        }
    }


    @Test
    public void testInsertDuplicateKeys() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;

        Set<Long> values = new HashSet<>();

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(0L, i * i));
                values.add(i*i);
            }

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
                Assert.assertTrue(clones.isEmpty());
            }
        }
    }

    @Test
    public void testUpdateDuplicateKeys() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;

        Set<Long> values = new HashSet<>();

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(0L, i * i));
                values.add(i*i);
            }

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
                Assert.assertTrue(clones.isEmpty());
            }

            tree.updateAll( new KeyValue<>(0L, 42L));

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertEquals(42L, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertEquals(42L, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }



    @Test
    public void testRemoveDuplicateKeys() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;

        Set<Long> values = new HashSet<>();

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(0L, i * i));
                values.add(i*i);
            }

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
                Assert.assertTrue(clones.isEmpty());
            }

            tree.removeAll(0L);

            Assert.assertFalse(tree.getKeyRange().isPresent());
            try (var all = tree.scan().open()) {
                Assert.assertFalse(all.hasNext());
            }
        }
    }


    @Test
    public void testUpdateDuplicateKeysWithPredicate() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;

        Set<Long> values = new HashSet<>();

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(0L, i * i));
                values.add(i*i);
            }

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
                Assert.assertTrue(clones.isEmpty());
            }

            tree.updateAll( new KeyValue<>(0L, 42L), v -> v.getValue() == 36);

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                clones.remove(36L);
                clones.add(42L);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                clones.remove(36L);
                clones.add(42L);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }


    @Test
    public void testRemoveDuplicateKeysWithPredicate() throws IOException {
        long numValues = 9*maxValuesPerLeaf/2;

        Set<Long> values = new HashSet<>();

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert(new KeyValue<>(0L, i * i));
                values.add(i*i);
            }

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues, i);
                Assert.assertTrue(clones.isEmpty());
            }

            tree.removeAll( 0L, v -> v.getValue() == 36);

            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                clones.remove(36L);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues-1, i);
                Assert.assertTrue(clones.isEmpty());
            }
        }

        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                var clones = new HashSet<>(values);
                clones.remove(36L);
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(0L, check.getKey().longValue());
                    Assert.assertTrue(clones.remove(check.getValue()));
                    i++;
                }
                Assert.assertEquals(numValues-1, i);
                Assert.assertTrue(clones.isEmpty());
            }
        }
    }



    @Test
    public void testUpdateFalsePredicate() throws IOException {
        final int numValues = 500;

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            // Update Key = 5, but predicate is false
            tree.updateAll( new KeyValue<>(5L, 5L), v -> v.getValue() == 0L );

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        // Re-open
        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }

    @Test
    public void testDeleteFalsePredicate() throws IOException {
        final int numValues = 500;

        try (var tree = createTree(config)) {
            for (long i = 0; i < numValues; i++) {
                tree.insert( new KeyValue<>(i,i*i) );
            }

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }

            // Remove Key = 5, but predicate is false
            tree.removeAll( 5L, v -> v.getValue() == 0L );

            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }

        // Re-open
        try (var tree = createTree(config)) {
            try (var all = tree.scan().open()) {
                int i = 0;
                while (all.hasNext()) {
                    var check = all.next();
                    Assert.assertEquals(i, check.getKey().longValue());
                    Assert.assertEquals(i * i, check.getValue().longValue());
                    i++;
                }
                Assert.assertEquals(numValues, i);
            }
        }
    }


}