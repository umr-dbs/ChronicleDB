package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeBoundingBox;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.Equal;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Filter implementation for the {@link Equal} predicate.
 * It uses min and/or max aggregates of numeric values to create
 * an SMA filter. It also uses the bounding-box predicate for spatial
 * equality checks.
 */
@MetaInfServices(Filter.class)
public class EqualImpl implements Filter<Equal> {

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<Equal> getPredicateClass() {
        return Equal.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, Equal expression) {
        var available = store.getAggregationOptimizer().getAvailableAggregates();
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (vars.isEmpty() || consts.isEmpty())
            return Optional.empty();

        Optional<Predicate<EventAggregationValues>> result = Optional.empty();

        var v = vars.values().iterator().next();
        var c = consts.values().iterator().next();
        Attribute.DataType vt = v.getDataType(store.getSchema(), EMPTY_BINDINGS);

        if (vt.isDecimal()) {
            var cv = ((Number) c.getValue()).doubleValue();
            AttributeMin min = new AttributeMin(v.getName());
            AttributeMax max = new AttributeMax(v.getName());

            if (available.contains(min)) {
                Predicate<EventAggregationValues> minP = eav -> eav.getAggregationValue(min, Number.class).map(x -> x.doubleValue() <= cv).orElse(true);
                result = Optional.of(minP);
            }
            if (available.contains(max)) {
                Predicate<EventAggregationValues> maxP = eav -> eav.getAggregationValue(max, Number.class).map(x -> x.doubleValue() >= cv).orElse(true);
                result = result.map(x -> x.and(maxP)).or(() -> Optional.of(maxP));
            }
        } else if (vt.isIntegral()) {
            var cv = ((Number) c.getValue()).longValue();
            AttributeMin min = new AttributeMin(v.getName());
            AttributeMax max = new AttributeMax(v.getName());

            if (available.contains(min)) {
                Predicate<EventAggregationValues> minP = eav -> eav.getAggregationValue(min, Number.class).map(x -> x.longValue() <= cv).orElse(true);
                result = Optional.of(minP);
            }
            if (available.contains(max)) {
                Predicate<EventAggregationValues> maxP = eav -> eav.getAggregationValue(max, Number.class).map(x -> x.longValue() >= cv).orElse(true);
                result = result.map(x -> x.and(maxP)).or(() -> Optional.of(maxP));
            }
        } else if (vt == Attribute.DataType.GEOMETRY) {
            var cv = BoundingBox.fromGeometry((Geometry) c.getValue());
            AttributeBoundingBox bb = new AttributeBoundingBox(v.getName());

            if (available.contains(bb)) {
                result = Optional.of(eav ->
                        eav.getAggregationValue(bb, BoundingBox.class)
                                .map(box -> box.intersects(cv)).orElse(true));
            }
        }
        return result;
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        return Optional.of(si -> {
            final var value = (Comparable<?>) (v.getKey() == 0 ? consts.get(1).getValue() : consts.get(0).getValue());
            return FilterUtil.createRange(
                    attr.getType(),
                    value,
                    value,
                    true,
                    true
            );
        });
    }
}
