package de.umr.chronicledb.event.wal;
//
//import de.umr.chronicledb.event.store.config.AttributeConfigPojo;
//import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo;
//import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.BlockFactoryType;
//import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.ByteOrder;
//import de.umr.chronicledb.event.store.config.BufferConfigPojo;
//import de.umr.chronicledb.event.store.config.BufferConfigPojo.BufferType;
//import de.umr.chronicledb.event.store.config.BufferConfigPojo.EvictionType;
//import de.umr.chronicledb.event.store.config.ContainerConfigPojo;
//import de.umr.chronicledb.event.store.config.EventSchemaConfigPojo;
//import de.umr.chronicledb.event.store.config.LightweightAttributeConfigPojo;
//import de.umr.chronicledb.event.store.config.LightweightConfigPojo;
//import de.umr.chronicledb.event.store.config.OutOfOrderConfigPojo;
//import de.umr.chronicledb.event.store.config.SecondaryIndexConfigPojo;
//import de.umr.chronicledb.event.store.event.SystemTimeWrapper;
//import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceLong;
//import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
//import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStoreLoader;
//import de.umr.chronicledb.event.store.tabPlus.base.AbstractTABPlusEventStore;
//import de.umr.chronicledb.event.store.tabPlus.config.TABPlusEventStoreConfigPojo;
//import de.umr.chronicledb.event.store.tabPlus.config.TABPlusEventStoreConfigPojo.Implementation;
//import de.umr.event.impl.SimpleEvent;
//import de.umr.event.schema.Attribute.DataType;
//import de.umr.event.schema.EventSchema;
//import org.junit.After;
//import org.junit.Assert;
//import org.junit.Before;
//import org.junit.Test;
//
//import java.io.IOException;
//import java.nio.file.DirectoryStream;
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.util.List;

///**
// * Exercises the store-side WAL recovery path — {@link AbstractTABPlusEventStore#getMaxSystemTime()},
// * {@link AbstractTABPlusEventStore#recoverInsert} and {@link WriteAheadLog#replay} — exactly as
// * {@code TABPlusEventStoreLoader.setupWal(...)} drives it on load.
// *
// * <p>Note: a full process-crash test (abandon a store, then reopen it in a new
// * process and let the loader replay) is intentionally not done here: the block
// * container acquires a JVM-wide {@link java.nio.channels.FileLock}, so opening the
// * same store twice in one JVM throws {@code OverlappingFileLockException}. This
// * test therefore logs to a standalone WAL and replays into a fresh store, which
// * covers the same recovery logic without a second store open.
// */
public class WalCrashRecoveryTest {

//    private Path storeDir;
//    private Path walDir;
//    private EventSchema schema;
//    private static final String NAME = "recoveryTest";
//
//    private TABPlusEventStoreConfigPojo config() {
//        EventSchemaConfigPojo sp = new EventSchemaConfigPojo(List.of(
//                new AttributeConfigPojo("A1", DataType.INTEGER, false)
//        ));
//        LightweightConfigPojo lwcp = new LightweightConfigPojo(
//                List.of("count"),
//                List.of(new LightweightAttributeConfigPojo("A1", List.of("count", "sum", "min", "max")))
//        );
//        BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, false, ByteOrder.LITTLE_ENDIAN);
//        BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
//        ContainerConfigPojo ccp = new ContainerConfigPojo();
//        OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);
//        List<SecondaryIndexConfigPojo> sidxs = List.of();
//        return new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.1f, sp, lwcp, bcp, ccp, bfcp, oooc, sidxs);
//    }
//
//    @Before
//    public void setUp() throws IOException {
//        storeDir = Files.createTempDirectory("wal-store");
//        walDir = Files.createTempDirectory("wal-standalone");
//        schema = new EventSchemaConfigPojo(List.of(
//                new AttributeConfigPojo("A1", DataType.INTEGER, false)
//        )).toSchema();
//        // Reset the shared system-time sequence so this test is independent.
//        AbstractTABPlusEventStore.systemTimeSequenceProvider = null;
//    }
//
//    @After
//    public void tearDown() throws IOException {
//        deleteRecursively(storeDir);
//        deleteRecursively(walDir);
//        AbstractTABPlusEventStore.systemTimeSequenceProvider = null;
//    }
//
//    @Test
//    public void recoversLoggedEventsIntoStore() throws IOException {
//        final int n = 500;
//
//        SystemTimeSequenceProvider seq = new SystemTimeSequenceLong();
//        seq.loadSystemTimeSequence(-1L);
//
//        AbstractTABPlusEventStore store = TABPlusEventStoreLoader.create(storeDir, NAME, config(), seq);
//
//        // 1) Simulate events having been logged to a WAL before a crash.
//        WriteAheadLog wal = WriteAheadLog.forSchema(walDir, NAME, schema);
//        for (int i = 0; i < n; i++) {
//            var event = new SystemTimeWrapper(new SimpleEvent(new Object[]{i}, 1000L + i), i);
//            wal.insert(WriteAheadLog.DEFAULT_TIME_SERIES_ID, event);
//        }
//        wal.checkpoint();   // durability point: everything now survives a crash
//        wal.close();
//
//        // 2) Recover into the (empty) store exactly as the loader does.
//        final long durableMax = store.getMaxSystemTime();
//        Assert.assertEquals("store starts empty", -1L, durableMax);
//        final long[] maxSeen = {durableMax};
//        long replayed = WriteAheadLog.forSchema(walDir, NAME, schema).replay((tsId, event) -> {
//            long st = event.getSystemTime();
//            if (st > maxSeen[0]) maxSeen[0] = st;
//            if (st > durableMax) store.recoverInsert(event);
//        });
//        seq.loadSystemTimeSequence(Math.max(seq.getLastSystemTimeSequence(), maxSeen[0]));
//
//        // 3) Verify all events are recovered and queryable.
//        Assert.assertEquals(n, replayed);
//        Assert.assertEquals("highest system time restored", n - 1, store.getMaxSystemTime());
//
//        int scanned = 0;
//        try (var cursor = store.scan().open()) {
//            while (cursor.hasNext()) {
//                cursor.next();
//                scanned++;
//            }
//        }
//        Assert.assertEquals("all recovered events are queryable", n, scanned);
//
//        // New inserts continue with strictly higher system times.
//        Assert.assertEquals(n, (long) seq.getNextSystemTimeSequence());
//
//        store.close();
//    }
//
//    private static void deleteRecursively(Path p) throws IOException {
//        if (p == null) return;
//        if (Files.isDirectory(p)) {
//            try (DirectoryStream<Path> s = Files.newDirectoryStream(p)) {
//                for (Path c : s) deleteRecursively(c);
//            }
//        }
//        Files.deleteIfExists(p);
//    }
}
