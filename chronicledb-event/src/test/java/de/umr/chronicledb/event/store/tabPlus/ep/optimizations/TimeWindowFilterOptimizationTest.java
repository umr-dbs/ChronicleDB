package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.event.ex.EPException;
import de.umr.expressions.definition.atomic.LongConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.logical.And;
import de.umr.expressions.definition.logical.Not;
import de.umr.expressions.definition.logical.Or;
import de.umr.expressions.definition.predicate.Between;
import de.umr.expressions.definition.predicate.Unequal;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import de.umr.jepc.v2.api.epa.window.TimeWindow;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

public class TimeWindowFilterOptimizationTest extends AbstractEPAOptimizationTest{

    @Test
    public void testFilterWithoutSMA() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Unequal(new Variable("inc"), new LongConstant(666L));

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterWithSMAFullRange() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Between(new Variable("inc"), new LongConstant(40_000L), new LongConstant(50_000L) );

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterWithSMARange() throws IOException, EPException {
        final int numEvents = 100_000;

        Range<Long> keyRange = new Range<>(45_000L, 48_000L, true, true);

        var cond = new Between(new Variable("inc"), new LongConstant(40_000L), new LongConstant(50_000L) );

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f, keyRange);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,keyRange);
            }
        }
    }

    @Test
    public void testFilterWithSMAAndBoth() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new And(
                new Between(new Variable("inc"), new LongConstant(45_000L), new LongConstant(55_000L) ),
                new Between(new Variable("dec"), new LongConstant(45_000L), new LongConstant(55_000L) )
        );


        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterWithSMAAndSingle() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new And(
                new Between(new Variable("inc"), new LongConstant(45_000L), new LongConstant(55_000L) ),
                new Unequal(new Variable("inc"), new LongConstant(46_666L))
        );


        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterNot() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Not(new Between(new Variable("inc"), new LongConstant(45_000L), new LongConstant(55_000L) ));


        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterWithSMAOrBoth() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Or(
                new Between(new Variable("inc"), new LongConstant(40_000L), new LongConstant(50_000L) ),
                new Between(new Variable("inc"), new LongConstant(60_000L), new LongConstant(70_000L) )
        );


        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterWithSMAOrSingle() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Or(
                new Between(new Variable("inc"), new LongConstant(40_000L), new LongConstant(50_000L) ),
                new Not(new Between(new Variable("inc"), new LongConstant(60_000L), new LongConstant(70_000L) ))
        );


        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new TimeWindow(new Stream(tabConfig.getName()),100,50), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

}