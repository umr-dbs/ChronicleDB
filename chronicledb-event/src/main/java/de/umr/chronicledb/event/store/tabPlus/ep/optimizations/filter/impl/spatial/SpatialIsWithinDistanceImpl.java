package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.DoubleConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.spatial.SpatialIsWithinDistance;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Filter implementation for the {@link SpatialIsWithinDistance} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialIsWithinDistanceImpl extends SpatialPredicateImpl<SpatialIsWithinDistance> {

    /**
     * Creates a new instance
     */
    public SpatialIsWithinDistanceImpl() {
        super(SpatialIsWithinDistance.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialIsWithinDistance expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        var aggLarge = new BoundingBox(
                agg.getMinX() + expr.getDistance(),
                agg.getMinY() + expr.getDistance(),
                agg.getMaxX() + expr.getDistance(),
                agg.getMaxY() + expr.getDistance()
        );
        return aggLarge.intersects(constant);
    }

    @Override
    public Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> translateSI(TABPlusEventStoreComponents store, SpatialIsWithinDistance expression, Range<Long> timeInterval) throws IOException {
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (!(vars.size() == 1 && consts.size() > 0)) return Optional.empty();

        consts.put(2, new DoubleConstant(expression.getDistance()));

        var v = vars.entrySet().iterator().next();
        try {
            return FilterUtil.getAttribute(v.getValue(), store).flatMap(attr ->
                    getRangeFunction(attr, v, consts).flatMap(rangeFunction ->
                            {
                                try {
                                    return FilterUtil.getSICursor(attr, store, rangeFunction, timeInterval, getFilterPredicate(v, consts));
                                } catch (IOException e) {
                                    throw new WrappingIOException(e);
                                }
                            }
                    )
            );
        } catch (WrappingIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        if (v.getKey() == 0) {
            return Optional.of(
                    si -> {
                        final Point[] points = getExpandedEnvelopePoints((Geometry) consts.get(1).getValue(), (double) consts.get(2).getValue());
                        return new Range<>(
                                points[0],
                                points[1],
                                true,
                                true
                        );
                    }
            );
        } else if (v.getKey() == 1) {
            return Optional.of(
                    si -> {
                        final Point[] points = getExpandedEnvelopePoints((Geometry) consts.get(0).getValue(), (double) consts.get(2).getValue());
                        return new Range<>(
                                points[0],
                                points[1],
                                true,
                                true
                        );
                    }
            );
        }
        return Optional.empty();
    }

    @Override
    public Predicate<SecondaryIndexEntry<?>> getFilterPredicate(Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        if (v.getKey() == 0) {
            return e -> ((Geometry) e.getKey()).isWithinDistance((Geometry) consts.get(1).getValue(), (double) consts.get(2).getValue());
        } else if (v.getKey() == 1) {
            return e -> ((Geometry) consts.get(0).getValue()).isWithinDistance((Geometry) e.getKey(), (double) consts.get(2).getValue());
        } else return super.getFilterPredicate(v, consts);
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return (g1, g2) -> true;
    }
}
