package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.expressions.definition.predicate.spatial.SpatialCrosses;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

import java.util.function.BiPredicate;

/**
 * Filter implementation for the {@link SpatialCrosses} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialCrossesImpl extends SpatialPredicateImpl<SpatialCrosses> {

    /**
     * Creates a new instance
     */
    public SpatialCrossesImpl() {
        super(SpatialCrosses.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialCrosses expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        return agg.intersects(constant);
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return Geometry::crosses;
    }
}
