package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.event.ex.EPException;
import de.umr.jepc.v2.api.epa.Aggregator;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.api.epa.aggregates.Maximum;
import de.umr.jepc.v2.api.epa.aggregates.Minimum;
import de.umr.jepc.v2.api.epa.aggregates.Sum;
import de.umr.jepc.v2.api.epa.window.CountWindow;
import de.umr.jepc.v2.api.epa.window.Window;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

abstract class WindowAggregationOptimizationTest extends AbstractEPAOptimizationTest {

    @Test
    public void testAggregationFullRangeW10000J1000() throws IOException, EPException {
        test(1000,100);
    }

    @Test
    public void testAggregationFullRangeW10000J1() throws IOException, EPException {
        test(10,1);
    }

    @Test
    public void testAggregationFullRangeAligned() throws IOException, EPException {
        test(eventsPerLeaf*10,eventsPerLeaf);
    }

    @Test
    public void testAggregationFullW10000J10000() throws IOException, EPException {
        test(10000,10000);
    }


    @Test
    public void testAggregationFullRangeW10000J501() throws IOException, EPException {
        test(10000,501);
    }

    @Test
    public void testAggregationFullRangeW10000J300() throws IOException, EPException {
        test(10000,300);
    }

    @Test
    public void testAggregationFullRangeW10000J700() throws IOException, EPException {
        test(10_000,700);
    }

    @Test
    public void testAggregationFullRangeW999J2() throws IOException, EPException {
        test(999,2);
    }

    @Test
    public void testAggregationFullRangeW1000J499() throws IOException, EPException {
        test(1000,499);
    }
    @Test
    public void testAggregationFullRangeW1000J501() throws IOException, EPException {
        test(1000,501);
    }

    @Test
    public void testAggregationFullRangeW1000J100() throws IOException, EPException {
        test(1000,100);
    }

    @Test
    public void testAggregationFullRangeW1000J99() throws IOException, EPException {
        test(1000,99);
    }

    @Test
    public void testAggregationFullRangeW1000J1000() throws IOException, EPException {
        test(1000,1000);
    }

    @Test
    public void testAggregationFullRangeW1000J10() throws IOException, EPException {
        test(1000,10);
    }

    @Test
    public void testAggregationFullRangeW1000J3() throws IOException, EPException {
        test(1000,3);
    }


    @Test
    public void testAggregationFullRangeW100J10() throws IOException, EPException {
        test(100,10);
    }

    @Test
    public void testAggregationFullRangeW100J7() throws IOException, EPException {
        test(100,7);
    }

    @Test
    public void testAggregationFullRangeW100J50() throws IOException, EPException {
        test(100,50);
    }

    @Test
    public void testAggregationFullRangeW100J100() throws IOException, EPException {
        test(100,100);
    }


    @Test
    public void testAggregationFullRangeW10J1() throws IOException, EPException {
        test(10,1);
    }

    @Test
    public void testAggregationFullRangeW10J3() throws IOException, EPException {
        test(10,3);
    }

    @Test
    public void testAggregationFullRangeW10J5() throws IOException, EPException {
        test(10,5);
    }

    @Test
    public void testAggregationFullRangeW10J7() throws IOException, EPException {
        test(10,7);
    }

    @Test
    public void testAggregationFullRangeW10J10() throws IOException, EPException {
        test(10,10);
    }

    protected abstract Window createWindow(EPA src, long size, long jump );

    private void test( long windowSize, long jump ) throws IOException, EPException {
        final int numEvents = 100;

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Aggregator agg = new Aggregator(
                    createWindow(new Stream(tabConfig.getName()), windowSize, jump),
                    new Minimum("inc", "inc_min"),
                    new Maximum("inc", "inc_max"),
                    new Sum("inc", "inc_sum")
            );

            var optimized = store.optimizeEPA(agg);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,agg,store.getKeyRange().orElseThrow());
            }
        }
    }
}
