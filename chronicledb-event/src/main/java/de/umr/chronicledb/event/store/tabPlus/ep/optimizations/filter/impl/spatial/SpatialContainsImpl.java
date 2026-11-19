package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.spatial.SpatialContains;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;

import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Filter implementation for the {@link SpatialContains} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialContainsImpl extends SpatialPredicateImpl<SpatialContains> {

    /**
     * Creates a new instance
     */
    public SpatialContainsImpl() {
        super(SpatialContains.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialContains expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        return variableOnLeft ? agg.contains(constant) : constant.intersects(agg);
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
                                false,
                                false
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
                                false,
                                false
                        );
                    }
            );
        }
        return Optional.empty();
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return Geometry::contains;
    }
}
