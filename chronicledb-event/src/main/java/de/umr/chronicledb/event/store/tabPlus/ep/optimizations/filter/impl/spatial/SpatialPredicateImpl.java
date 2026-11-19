package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;


import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeBoundingBox;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.Expression;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.SpatialConstant;
import de.umr.expressions.definition.atomic.Variable;
import org.locationtech.jts.geom.*;

import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Base class for all Filters on spatial attributes. All subclasses
 * utilize the bounding box aggregate for SMA-based filtering.
 *
 * @param <T> The actual expression type.
 */
public abstract class SpatialPredicateImpl<T extends Expression> implements Filter<T> {

    private static final GeometryFactory gf = new GeometryFactory();

    /**
     * The actual expression class
     */
    private final Class<T> clazz;

    /**
     * Creates a new instance.
     *
     * @param clazz The actual expression class
     */
    SpatialPredicateImpl(Class<T> clazz) {
        this.clazz = clazz;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Class<T> getPredicateClass() {
        return clazz;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, T expression) {
        var available = store.getAggregationOptimizer().getAvailableAggregates();
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (vars.isEmpty() || consts.isEmpty())
            return Optional.empty();

        var v = vars.entrySet().iterator().next();
        var c = consts.entrySet().iterator().next();
        var cbb = BoundingBox.fromGeometry(((SpatialConstant) c.getValue()).getValue());
        var vt = v.getValue().getDataType(store.getSchema(), EMPTY_BINDINGS);
        var bb = new AttributeBoundingBox(v.getValue().getName());

        if (vt != Attribute.DataType.GEOMETRY || !available.contains(bb)) {
            return Optional.empty();
        }

        return Optional.of(eav -> eav.getAggregationValue(bb, BoundingBox.class)
                .map(box -> compare(expression, box, cbb, v.getKey() < c.getKey()))
                .orElse(true));
    }

    /**
     * Compares the bounding box of the aggregate with the constant one.
     *
     * @param expression     The original expression.
     * @param agg            The SMA bounding box.
     * @param constant       The constant bounding box as given by the filter condition.
     * @param variableOnLeft Indicator whether the variable is placed on the left side of the comparison.
     * @return <code>true</code> if the data summarized by the aggregate is relevant for the filter, <code>false</code> otherwise.
     */
    protected abstract boolean compare(T expression, BoundingBox agg, BoundingBox constant, boolean variableOnLeft);

    static Point[] getEnvelopePoints(Geometry geometry) {
        final Coordinate[] coordinates = geometry.getEnvelope().getCoordinates();
        return new Point[] {
                gf.createPoint(coordinates[0]),
                gf.createPoint(coordinates[coordinates.length > 1 ? 2 : 0])
        };
    }

    static Point[] getExpandedEnvelopePoints(Geometry geometry, double distance) {
        final Geometry env = geometry.getEnvelope();
        Envelope expandedEnv;
        if (env instanceof Point) {
            expandedEnv = new Envelope(env.getCoordinate());
        } else {
            expandedEnv = new Envelope(env.getCoordinates()[0], env.getCoordinates()[2]);
        }
        expandedEnv.expandBy(distance);
        return new Point[] {
                gf.createPoint(new Coordinate(expandedEnv.getMinX(), expandedEnv.getMinY())),
                gf.createPoint(new Coordinate(expandedEnv.getMaxX(), expandedEnv.getMaxY()))
        };
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        if (v.getKey() == 0) {
            return Optional.of(
                    si -> {
                        final Point[] points = getEnvelopePoints((Geometry) consts.get(1).getValue());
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
                        final Point[] points = getEnvelopePoints((Geometry) consts.get(0).getValue());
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
            return e -> getGeometryPredicate().test((Geometry) e.getKey(), (Geometry) consts.get(1).getValue());
        } else if (v.getKey() == 1) {
            return e -> getGeometryPredicate().test((Geometry) consts.get(0).getValue(), (Geometry) e.getKey());
        } else return Filter.super.getFilterPredicate(v, consts);
    }

    protected abstract BiPredicate<Geometry, Geometry> getGeometryPredicate();
}
