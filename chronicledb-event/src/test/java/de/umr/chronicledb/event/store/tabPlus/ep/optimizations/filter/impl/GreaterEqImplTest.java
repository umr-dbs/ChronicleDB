package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterTest;
import de.umr.expressions.definition.atomic.FloatConstant;
import de.umr.expressions.definition.atomic.IntConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.GreaterEq;
import org.junit.Assert;
import org.junit.Test;

import java.util.Set;

public class GreaterEqImplTest extends FilterTest {

    @Test
    public void testIntegralVarLeft() {
        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new Variable("Int"), new IntConstant(1));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 2))),
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 1)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Int"), 0)))

        );
    }

    @Test
    public void testIntegralVarLeftNoAggregate() {
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Int"));

        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new Variable("Int"), new IntConstant(1));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }

    @Test
    public void testIntegralVarRight() {
        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new IntConstant(1), new Variable("Int"));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 0)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 1))),
                create(Set.of(new KeyValue<>(new AttributeMin("Int"), 2)))
        );
    }

    @Test
    public void testIntegralVarRightNoAggregate() {
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Int"));

        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new IntConstant(1),new Variable("Int"));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }


    @Test
    public void testDecimalVarLeft() {
        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new Variable("Float"), new FloatConstant(1.0f));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 1.0f))),
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 2.0f)))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMax("Float"), 0.0f)))
        );
    }

    @Test
    public void testDecimalVarLeftNoAggregate() {
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMax("Float"));

        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new Variable("Float"), new FloatConstant(1.0f));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }

    @Test
    public void testDecimalVarRight() {
        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new FloatConstant(1.0f), new Variable("Float"));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 0.0f)))

        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 1.0f))),
                create(Set.of(new KeyValue<>(new AttributeMin("Float"), 2.0f)))
        );
    }

    @Test
    public void testDecimalVarRightNoAggregate() {
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeMin("Float"));

        var impl = new GreaterEqImpl();
        var condition = new GreaterEq(new FloatConstant(1.0f),new Variable("Float"));
        Assert.assertSame(GreaterEq.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }


}