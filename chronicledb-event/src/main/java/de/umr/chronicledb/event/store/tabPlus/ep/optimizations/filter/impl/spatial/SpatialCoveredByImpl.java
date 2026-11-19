package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.expressions.definition.predicate.spatial.SpatialCoveredBy;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

import java.util.function.BiPredicate;

/**
 * Filter implementation for the {@link SpatialCoveredBy} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialCoveredByImpl extends SpatialPredicateImpl<SpatialCoveredBy> {

    /**
     * Creates a new instance
     */
    public SpatialCoveredByImpl() {
        super(SpatialCoveredBy.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialCoveredBy expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        return variableOnLeft ? constant.intersects(agg) : agg.contains(constant);
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return Geometry::coveredBy;
    }
}
