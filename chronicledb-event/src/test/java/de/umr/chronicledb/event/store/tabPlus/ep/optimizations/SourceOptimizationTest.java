package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.event.ex.EPException;
import de.umr.jepc.v2.api.epa.Stream;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

public class SourceOptimizationTest extends AbstractEPAOptimizationTest {

    @Test
    public void testFullScan() throws IOException, EPException {
        final int numEvents = 100_000;

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Stream s = new Stream(tabConfig.getName());
            var optimized = store.optimizeEPA(s);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,s,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testRangeScan() throws IOException, EPException {
        final int numEvents = 100_000;

        Range<Long> keyRange = new Range<>(10_000L, 90_000L, true, true);

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Stream s = new Stream(tabConfig.getName());
            var optimized = store.optimizeEPA(s, keyRange);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,s, keyRange);
            }
        }
    }
}
