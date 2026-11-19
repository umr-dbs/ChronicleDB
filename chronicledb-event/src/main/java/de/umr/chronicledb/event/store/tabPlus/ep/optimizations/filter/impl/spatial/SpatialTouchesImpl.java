package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.expressions.definition.predicate.spatial.SpatialTouches;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

import java.util.function.BiPredicate;

/**
 * Filter implementation for the {@link SpatialTouches} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialTouchesImpl extends SpatialPredicateImpl<SpatialTouches> {

    /**
     * Creates a new instance
     */
    public SpatialTouchesImpl() {
        super(SpatialTouches.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialTouches expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        return agg.intersects(constant);
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return Geometry::touches;
    }
}
