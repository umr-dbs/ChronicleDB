package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeBoundingBox;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox.BoundingBox;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterTest;
import de.umr.expressions.definition.atomic.SpatialConstant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.spatial.SpatialIntersects;
import org.junit.Assert;
import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;

import java.util.Set;

public class SpatialIntersectsImplTest extends FilterTest {

    private static final Geometry RECTANGLE = new GeometryFactory().createPolygon(new Coordinate[]{
            new Coordinate(-1,-1),
            new Coordinate(1,-1),
            new Coordinate(1,1),
            new Coordinate(-1,1),
            new Coordinate(-1,-1)
    });

    @Test
    public void testVarLeft() {
        var impl = new SpatialIntersectsImpl();
        var condition = new SpatialIntersects(new Variable("Geometry"), new SpatialConstant(RECTANGLE));
        Assert.assertSame(SpatialIntersects.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        // The aggregate must intersect the constant in this case
        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-2,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-1,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,1,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,2,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,1,0)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,0,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,0,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(0,-1,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-3,-3,-1,-1))))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-3,-3,-2,-2))))
        );
    }

    @Test
    public void testVarRight() {
        var impl = new SpatialIntersectsImpl();
        var condition = new SpatialIntersects(new SpatialConstant(RECTANGLE),new Variable("Geometry"));
        Assert.assertSame(SpatialIntersects.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertTrue(result.isPresent());

        // The aggregate must intersect the constant in this case
        expectAllTrue(result,
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-2,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-1,2,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,1,2)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-2,-2,2,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,1,0)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,-1,0,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-1,0,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(0,-1,1,1)))),
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-3,-3,-1,-1))))
        );

        expectAllFalse(result,
                create(Set.of(new KeyValue<>(new AttributeBoundingBox("Geometry"), new BoundingBox(-3,-3,-2,-2))))
        );
    }

    @Test
    public void testGeometryNoAgg() {
        // Remove agg
        store.getAggregationOptimizer().getAvailableAggregates().remove(new AttributeBoundingBox("Geometry"));

        var impl = new SpatialIntersectsImpl();
        var condition = new SpatialIntersects(new Variable("Geometry"), new SpatialConstant(RECTANGLE));
        Assert.assertSame(SpatialIntersects.class, impl.getPredicateClass());
        var result = impl.translateSMA(store, condition);
        Assert.assertFalse(result.isPresent());
    }



}