package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterTest;
import de.umr.expressions.definition.atomic.FloatConstant;
import de.umr.expressions.definition.atomic.IntConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.Between;
import org.junit.Assert;
import org.junit.Test;

import java.util.Set;

public class BetweenImplTest extends FilterTest {

    @Test
    public void testIntegralMinMax() {
        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Int"), new IntConstant(1), new IntConstant(4));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0), new KeyValue<>(new AttributeMax("Int"), 1 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0), new KeyValue<>(new AttributeMax("Int"), 2 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0), new KeyValue<>(new AttributeMax("Int"), 3 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0), new KeyValue<>(new AttributeMax("Int"), 5 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 1), new KeyValue<>(new AttributeMax("Int"), 2 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 1), new KeyValue<>(new AttributeMax("Int"), 4 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 1), new KeyValue<>(new AttributeMax("Int"), 5 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 2), new KeyValue<>(new AttributeMax("Int"), 4 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 2), new KeyValue<>(new AttributeMax("Int"), 5 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 4), new KeyValue<>(new AttributeMax("Int"), 5 )))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), -2), new KeyValue<>(new AttributeMax("Int"), 0 ))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 5), new KeyValue<>(new AttributeMax("Int"), 7 )))
        );
    }

    @Test
    public void testIntegralMin() {
        // Remove the max
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Int"));
        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Int"), new IntConstant(1), new IntConstant(4));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 1))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 2))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 4)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 5)))
        );
    }

    @Test
    public void testIntegralMax() {
        // Remove the min
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Int"));

        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Int"), new IntConstant(1), new IntConstant(4));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 1 ))),
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 2 ))),
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 4 ))),
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 5 )))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 0 )))
        );
    }

    @Test
    public void testIntegralNone() {
        // Remove both aggregates
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Int"));
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Int"));

        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Int"), new IntConstant(1), new IntConstant(4));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }


    @Test
    public void testDecimalMinMax() {
        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Float"), new FloatConstant(1.0f), new FloatConstant(4.0f));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f), new KeyValue<>(new AttributeMax("Float"), 1.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f), new KeyValue<>(new AttributeMax("Float"), 2.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f), new KeyValue<>(new AttributeMax("Float"), 3.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f), new KeyValue<>(new AttributeMax("Float"), 5.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 1.0f), new KeyValue<>(new AttributeMax("Float"), 2.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 1.0f), new KeyValue<>(new AttributeMax("Float"), 4.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 1.0f), new KeyValue<>(new AttributeMax("Float"), 5.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 2.0f), new KeyValue<>(new AttributeMax("Float"), 4.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 2.0f), new KeyValue<>(new AttributeMax("Float"), 5.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 4.0f), new KeyValue<>(new AttributeMax("Float"), 5.0f)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), -2.0f), new KeyValue<>(new AttributeMax("Float"), 0.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 5.0f), new KeyValue<>(new AttributeMax("Float"), 7.0f)))
        );
    }

    @Test
    public void testDecimalMin() {
        // Remove the max
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Float"));
        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Float"), new FloatConstant(1.0f), new FloatConstant(4.0f));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 1.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 2.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 4.0f)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 5.0f)))
        );
    }

    @Test
    public void testDecimalMax() {
        // Remove the min
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Float"));

        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Float"), new FloatConstant(1.0f), new FloatConstant(4.0f));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 1.0f))),
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 2.0f))),
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 4.0f))),
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 5.0f)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 0.0f)))
        );
    }

    @Test
    public void testDecimalNone() {
        // Remove both aggregates
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Float"));
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Float"));

        var impl = new BetweenImpl();
        var condition = new Between(new Variable("Float"), new FloatConstant(1.0f), new FloatConstant(4.0f));
        Assert.assertSame(Between.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }


}