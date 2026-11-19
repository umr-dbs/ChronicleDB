package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.ep.CursorSourceEPA;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.index.tabplus.base.ForwardVisitorCursor;
import de.umr.chronicledb.index.tabplus.base.VisitorCursor;
import de.umr.event.ex.EPException;
import de.umr.event.impl.SimpleEvent;
import de.umr.expressions.definition.Expression;
import de.umr.expressions.definition.atomic.*;
import de.umr.expressions.definition.logical.And;
import de.umr.expressions.definition.logical.Not;
import de.umr.expressions.definition.logical.Or;
import de.umr.expressions.definition.predicate.Between;
import de.umr.expressions.definition.predicate.Unequal;
import de.umr.expressions.definition.predicate.spatial.SpatialWithin;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import org.junit.Assert;
import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;

import java.io.IOException;
import java.util.Map;

public class FilterOptimizationTest extends AbstractEPAOptimizationTest {

    @Test
    public void testFilterWithoutSMA() throws IOException, EPException {
        final int numEvents = 100_000;

        var cond = new Unequal(new Variable("inc"), new LongConstant(666L));

        try ( var store = createStore() ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testSISelectivity() throws IOException, EPException {
        final int numEvents = 1_000;

        final double selectivityLimit = 0.01;

        Map<Expression, Class<?>> conditions = Map.of(
                new Between(
                        new Variable("inc"),
                        new LongConstant(100L),
                        new DoubleConstant(100L + numEvents * selectivityLimit - 1)
                ), FilterUtil.EventMergeCursor.class,
                new Between(
                        new Variable("inc"),
                        new LongConstant(990L),
                        new DoubleConstant(990L + numEvents * selectivityLimit)
                ), FilterUtil.EventMergeCursor.class,
                new Between(
                        new Variable("inc"),
                        new LongConstant(100L),
                        new DoubleConstant(100L + numEvents * selectivityLimit)
                ), VisitorCursor.class
        );

        try ( var store = createStoreWithSI("inc") ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            for (var cond : conditions.entrySet()) {
                Filter f = new Filter(new Stream(tabConfig.getName()), cond.getKey());
                var optimized = store.optimizeEPA(f);

                Assert.assertTrue(((CursorSourceEPA) optimized).getCursor().getClass().isAssignableFrom(cond.getValue()));

                try (var c = ((CursorSourceEPA) optimized).getCursor().open()) {
                    validateResults(c, store, f, store.getKeyRange().orElseThrow());
                }
            }
        }
    }



    @Test
    public void testFilterWithSIFullRange() throws IOException, EPException {
        final int numEvents = 10_000;

        final var cond = new Between(
                new Variable("inc"),
                new LongConstant(4_000L),
                new LongConstant(4_099L)
        );

        try ( var store = createStoreWithSI("inc") ) {
            for ( int i = 0; i < numEvents; i++ )
                store.insert( createDefaultEvent(i,numEvents) );

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);
            Assert.assertTrue(((CursorSourceEPA) optimized).getCursor() instanceof FilterUtil.EventMergeCursor);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

    @Test
    public void testFilterResultOrder() throws IOException, EPException {
        final int numEvents = 1_000;

        final var cond = new Between(
                new Variable("dec"),
                new LongConstant(100L),
                new LongConstant(109L)
        );

        try ( var store = createStoreWithSI("dec") ) {
            for ( long i = 0; i < numEvents; i++ )
                if (i % 2 == 0) store.insert( new SimpleEvent(new Object[] {i, numEvents - i - 1}, i) );

            for ( long i = 0; i < numEvents; i++ )
                if (i % 2 == 1) store.insert( new SimpleEvent(new Object[] {i, numEvents - i - 1}, i) );

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);
            Assert.assertTrue(((CursorSourceEPA) optimized).getCursor() instanceof FilterUtil.EventMergeCursor);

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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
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

            Filter f = new Filter(new Stream(tabConfig.getName()), cond);
            var optimized = store.optimizeEPA(f);

            Assert.assertTrue(optimized instanceof CursorSourceEPA);

            try ( var c = ((CursorSourceEPA) optimized).getCursor().open() ) {
                validateResults(c,store,f,store.getKeyRange().orElseThrow());
            }
        }
    }

}
