package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.expressions.definition.predicate.spatial.SpatialCovers;
import org.kohsuke.MetaInfServices;
import org.locationtech.jts.geom.Geometry;

import java.util.function.BiPredicate;

/**
 * Filter implementation for the {@link SpatialCovers} predicate.
 */
@MetaInfServices(Filter.class)
public class SpatialCoversImpl extends SpatialPredicateImpl<SpatialCovers> {

    /**
     * Creates a new instance
     */
    public SpatialCoversImpl() {
        super(SpatialCovers.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean compare(SpatialCovers expr, BoundingBox agg, BoundingBox constant, boolean variableOnLeft) {
        return variableOnLeft ? agg.contains(constant) : constant.intersects(agg);
    }

    @Override
    protected BiPredicate<Geometry, Geometry> getGeometryPredicate() {
        return Geometry::covers;
    }
}
