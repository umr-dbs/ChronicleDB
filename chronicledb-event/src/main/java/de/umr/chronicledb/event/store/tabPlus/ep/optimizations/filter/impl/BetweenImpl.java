package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.Between;
import org.kohsuke.MetaInfServices;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Filter implementation for the {@link Between} predicate.
 * It uses min and/or max aggregates of numeric values to create
 * an SMA filter.
 */
@MetaInfServices(Filter.class)
public class BetweenImpl implements Filter<Between> {

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<Between> getPredicateClass() {
        return Between.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, Between expression) {
        var available = store.getAggregationOptimizer().getAvailableAggregates();
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (!(vars.containsKey(0) && consts.containsKey(1) && consts.containsKey(2)))
            return Optional.empty();

        Optional<Predicate<EventAggregationValues>> result = Optional.empty();

        var v = vars.get(0);
        var l = consts.get(1);
        var u = consts.get(2);
        Attribute.DataType vt = v.getDataType(store.getSchema(), EMPTY_BINDINGS);

        if (vt.isDecimal()) {
            var lv = ((Number) l.getValue()).doubleValue();
            var uv = ((Number) u.getValue()).doubleValue();
            AttributeMin min = new AttributeMin(v.getName());
            AttributeMax max = new AttributeMax(v.getName());

            if (available.contains(min)) {
                Predicate<EventAggregationValues> minP = eav -> eav.getAggregationValue(min, Number.class).map(x -> x.doubleValue() <= uv).orElse(true);
                result = Optional.of(minP);
            }
            if (available.contains(max)) {
                Predicate<EventAggregationValues> maxP = eav -> eav.getAggregationValue(max, Number.class).map(x -> x.doubleValue() >= lv).orElse(true);
                result = result.map(x -> x.and(maxP)).or(() -> Optional.of(maxP));
            }
        } else if (vt.isIntegral()) {
            var lv = ((Number) l.getValue()).longValue();
            var uv = ((Number) u.getValue()).longValue();
            AttributeMin min = new AttributeMin(v.getName());
            AttributeMax max = new AttributeMax(v.getName());

            if (available.contains(min)) {
                Predicate<EventAggregationValues> minP = eav -> eav.getAggregationValue(min, Number.class).map(x -> x.longValue() <= uv).orElse(true);
                result = Optional.of(minP);
            }
            if (available.contains(max)) {
                Predicate<EventAggregationValues> maxP = eav -> eav.getAggregationValue(max, Number.class).map(x -> x.longValue() >= lv).orElse(true);
                result = result.map(x -> x.and(maxP)).or(() -> Optional.of(maxP));
            }
        }
        return result;
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        if (v.getKey() == 0) {
            return Optional.of(si -> FilterUtil.createRange(
                    attr.getType(),
                    (Comparable<?>) consts.get(1).getValue(),
                    (Comparable<?>) consts.get(2).getValue(),
                    true,
                    true
            ));
        } else if (v.getKey() == 1) {
            return Optional.of(si -> FilterUtil.createRange(
                    attr.getType(),
                    FilterUtil.getMin(attr, si),
                    (Comparable<?>) consts.get(0).getValue(),
                    true,
                    true
            ));
        } else {
            return Optional.of(si -> FilterUtil.createRange(
                    attr.getType(),
                    (Comparable<?>) consts.get(0).getValue(),
                    FilterUtil.getMax(attr, si),
                    true,
                    true
            ));
        }
    }
}
