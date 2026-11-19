package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.block;

import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.event.util.TestUtil;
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
import java.util.HashMap;
import java.util.Map;

public class BlockStoreTest {

    private final LongSerializer serializer = LongSerializer.INSTANCE;

    private final int blockSize = 128;

    private final int elementsPerBlock = (blockSize-Short.BYTES) / serializer.getSerializedSize();

    private static final Path dir = TestUtil.TEST_ROOT_DIR.resolve("ooo");

    private static final Path file = dir.resolve("block.ooo");

    @Before
    @After
    public void wipe() throws IOException {
        IOUtil.deleteDirectoryRecursively(dir);
        Files.createDirectories(dir);
    }

    private BlockStore<Long> createStore() throws IOException {
        return new BlockStore<>(file, blockSize, false, new ByteBufferBlockFactory(false, ByteOrder.nativeOrder()), 3*blockSize, serializer);
    }

    @Test
    public void testAppendFirstBlock() throws IOException {
        try ( var bs = createStore() ) {
            for (int i = 0; i < elementsPerBlock; i++ ) {
                bs.append((long) i);
            }

            var ei = bs.iterate();
            for (int i = 0; i < elementsPerBlock; i++) {
                Assert.assertTrue(ei.hasNext());
                Assert.assertEquals(Long.valueOf(i), ei.next());
            }
        }

        try ( var bs = createStore() ) {
            var ei = bs.iterate();
            for (int i = 0; i < elementsPerBlock; i++) {
                Assert.assertTrue(ei.hasNext());
                Assert.assertEquals(Long.valueOf(i), ei.next());
            }
        }
    }

    @Test
    public void testAppendMultipleBlocks() throws IOException {
        try ( var bs = createStore() ) {
            for ( int i = 0; i < elementsPerBlock*2; i++ ) {
                bs.append( (long) i );
            }

            var ei = bs.iterate();
            for (int i = 0; i < elementsPerBlock * 2; i++) {
                Assert.assertTrue(ei.hasNext());
                Assert.assertEquals(Long.valueOf(i), ei.next());
            }
        }

        try ( var bs = createStore() ) {
            var ei = bs.iterate();
            for (int i = 0; i < elementsPerBlock * 2; i++) {
                Assert.assertTrue(ei.hasNext());
                Assert.assertEquals(Long.valueOf(i), ei.next());
            }
        }
    }


    @Test
    public void testGetWithOffset() throws IOException {

        Map<Integer,Integer> offsetMap = new HashMap<>();

        try ( var bs = createStore() ) {
            for ( int i = 0; i < elementsPerBlock*2; i++ ) {
                offsetMap.put(i, bs.append( (long) i ) );
            }

            for (var e : offsetMap.entrySet() ) {
                Assert.assertEquals(e.getKey().longValue(), bs.getFromOffset(e.getValue()).longValue());
            }
        }

        try ( var bs = createStore() ) {
            for (var e : offsetMap.entrySet() ) {
                Assert.assertEquals(e.getKey().longValue(), bs.getFromOffset(e.getValue()).longValue());
            }
        }
    }

}
