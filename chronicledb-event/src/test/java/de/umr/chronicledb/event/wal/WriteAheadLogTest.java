package de.umr.chronicledb.event.wal;

//import de.umr.chronicledb.event.serialization.SystemTimeEventSerializer;
//import de.umr.chronicledb.event.serialization.SystemTimeKeySerializer;
//import de.umr.chronicledb.event.store.config.AttributeConfigPojo;
//import de.umr.chronicledb.event.store.config.EventSchemaConfigPojo;
//import de.umr.chronicledb.event.store.event.SystemTimeEvent;
//import de.umr.chronicledb.event.store.event.SystemTimeKey;
//import de.umr.chronicledb.event.store.event.SystemTimeWrapper;
//import de.umr.chronicledb.index.IndexValueDescription;
//import de.umr.event.impl.SimpleEvent;
//import de.umr.event.schema.Attribute.DataType;
//import de.umr.event.schema.EventSchema;
//import org.junit.After;
//import org.junit.Assert;
//import org.junit.Before;
//import org.junit.Test;
//
//import java.io.IOException;
//import java.nio.ByteBuffer;
//import java.nio.channels.FileChannel;
//import java.nio.file.DirectoryStream;
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.nio.file.StandardOpenOption;
//import java.util.ArrayList;
//import java.util.HashMap;
//import java.util.List;
//import java.util.Map;

///**
// * Unit tests for the {@link WriteAheadLog} package, exercising the real
// * schema-compiled event serializer through the WAL: append/replay round-trips,
// * segment rotation, torn-tail tolerance, and {@link WriteAheadLog#discard()}.
// */
public class WriteAheadLogTest {
//
//    private Path dir;
//    private EventSchema schema;
//
//    @Before
//    public void setUp() throws IOException {
//        dir = Files.createTempDirectory("wal-test");
//        schema = new EventSchemaConfigPojo(List.of(
//                new AttributeConfigPojo("value", DataType.INTEGER, false),
//                new AttributeConfigPojo("measure", DataType.DOUBLE, false)
//        )).toSchema();
//    }
//
//    @After
//    public void tearDown() throws IOException {
//        if (dir != null)
//            deleteRecursively(dir);
//    }
//
//    /** Application timestamp t1 = 1000+i, systemTime = i, attributes {i, (double) i}. */
//    private SystemTimeEvent event(int i) {
//        return new SystemTimeWrapper(new SimpleEvent(new Object[]{i, (double) i}, 1000L + i), i);
//    }
//
//    private WalConfig<SystemTimeKey, SystemTimeEvent> config(String name, long segmentSize, int pageSize) {
//        IndexValueDescription<SystemTimeKey, SystemTimeEvent> desc = new IndexValueDescription<>(
//                SystemTimeKey::new,
//                SystemTimeKeySerializer.INSTANCE,
//                SystemTimeEventSerializer.create(schema),
//                SystemTimeEventSerializer::extractKey);
//        Map<Long, IndexValueDescription<SystemTimeKey, SystemTimeEvent>> map = new HashMap<>();
//        map.put(WriteAheadLog.DEFAULT_TIME_SERIES_ID, desc);
//        return new WalConfig<>(dir, name, segmentSize, pageSize, false, map);
//    }
//
//    @Test
//    public void appendReplayRoundTrip() throws IOException {
//        final int n = 5000; // spans many in-memory pages within a segment
//        WriteAheadLog wal = WriteAheadLog.forSchema(dir, "stream", schema);
//        for (int i = 0; i < n; i++)
//            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, event(i));
//        wal.close(); // flushes buffered page and closes the channel, keeping files
//
//        List<SystemTimeEvent> recovered = new ArrayList<>();
//        WriteAheadLog reopened = WriteAheadLog.forSchema(dir, "stream", schema);
//        long count = reopened.replay((tsId, ev) -> recovered.add(ev));
//        reopened.close();
//
//        Assert.assertEquals(n, count);
//        Assert.assertEquals(n, recovered.size());
//        for (int i = 0; i < n; i++) {
//            SystemTimeEvent ev = recovered.get(i);
//            Assert.assertEquals("systemTime", i, ev.getSystemTime());
//            Assert.assertEquals("t1", 1000L + i, ev.getT1());
//            Assert.assertEquals("attr0", i, ((Number) ev.get(0)).intValue());
//            Assert.assertEquals("attr1", (double) i, ((Number) ev.get(1)).doubleValue(), 0.0);
//        }
//    }
//
//    @Test
//    public void replaySpansMultipleSegments() throws IOException {
//        // Tiny segment + page sizes force many rollovers.
//        WalConfig<SystemTimeKey, SystemTimeEvent> cfg = config("rot", 4096, 512);
//        WriteAheadLog wal = new WriteAheadLog(cfg);
//        final int n = 2000;
//        for (int i = 0; i < n; i++)
//            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, event(i));
//        wal.close();
//
//        Assert.assertTrue("expected multiple segment files", countSegments("rot") > 1);
//
//        List<SystemTimeEvent> recovered = new ArrayList<>();
//        long count = new WriteAheadLog(cfg).replay((tsId, ev) -> recovered.add(ev));
//        Assert.assertEquals(n, count);
//        for (int i = 0; i < n; i++)
//            Assert.assertEquals(i, recovered.get(i).getSystemTime());
//    }
//
//    @Test
//    public void tornTailIsIgnored() throws IOException {
//        final int n = 200;
//        WriteAheadLog wal = WriteAheadLog.forSchema(dir, "stream", schema);
//        for (int i = 0; i < n; i++)
//            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, event(i));
//        wal.close();
//
//        // Simulate a crash mid-write: append a partial (undersized) record header.
//        Path last = lastSegment("stream");
//        try (FileChannel ch = FileChannel.open(last, StandardOpenOption.WRITE)) {
//            ch.position(ch.size());
//            ch.write(ByteBuffer.wrap(new byte[]{7, 7, 7}));
//        }
//
//        List<SystemTimeEvent> recovered = new ArrayList<>();
//        long count = WriteAheadLog.forSchema(dir, "stream", schema).replay((tsId, ev) -> recovered.add(ev));
//
//        Assert.assertEquals("all complete records recovered despite torn tail", n, count);
//        Assert.assertEquals(n - 1, recovered.get(n - 1).getSystemTime());
//    }
//
//    @Test
//    public void discardEmptiesTheLog() throws IOException {
//        WriteAheadLog wal = WriteAheadLog.forSchema(dir, "stream", schema);
//        for (int i = 0; i < 100; i++)
//            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, event(i));
//        wal.checkpoint();
//        wal.discard();
//        wal.close();
//
//        long count = WriteAheadLog.forSchema(dir, "stream", schema)
//                .replay((tsId, ev) -> { throw new AssertionError("log should be empty after discard"); });
//        Assert.assertEquals(0, count);
//    }
//
//    /* ------------------------------------------------------------------ */
//
//    private int countSegments(String name) throws IOException {
//        int n = 0;
//        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, name + ".*.wal")) {
//            for (Path ignored : ds) n++;
//        }
//        return n;
//    }
//
//    private Path lastSegment(String name) throws IOException {
//        Path last = null;
//        long max = -1;
//        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, name + ".*.wal")) {
//            for (Path p : ds) {
//                String fn = p.getFileName().toString();
//                long id = Long.parseLong(fn.substring((name + ".").length(), fn.length() - ".wal".length()));
//                if (id > max) {
//                    max = id;
//                    last = p;
//                }
//            }
//        }
//        return last;
//    }
//
//    private static void deleteRecursively(Path p) throws IOException {
//        if (Files.isDirectory(p)) {
//            try (DirectoryStream<Path> s = Files.newDirectoryStream(p)) {
//                for (Path c : s) deleteRecursively(c);
//            }
//        }
//        Files.deleteIfExists(p);
//    }
}
