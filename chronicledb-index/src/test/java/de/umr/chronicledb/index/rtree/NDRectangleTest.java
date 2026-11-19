package de.umr.chronicledb.index.rtree;

import de.umr.chronicledb.index.rtree.ndgeometry.NDCoordinate;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import org.junit.Assert;
import org.junit.Test;

public class NDRectangleTest {

    private NDRectangle create2DRectangle(double x1, double y1, double x2, double y2) {
        var a1 = new NDCoordinate(x1, y1);
        var a2 = new NDCoordinate(x2, y2);
        return new NDRectangle(a1, a2);
    }

    private NDRectangle create3DRectangle(double x1, double y1, double z1, double x2, double y2, double z2) {
        var a1 = new NDCoordinate(x1, y1, z1);
        var a2 = new NDCoordinate(x2, y2, z2);
        return new NDRectangle(a1, a2);
    }

    @Test
    public void overlap2DTest() {
        // rectangle A and B overlap with area 1 but rectangle C overlaps with neither of those
        var rectangleA = create2DRectangle(0, 0, 2, 2);
        var rectangleB = create2DRectangle(3.5, 4, 1, 1);
        var rectangleC = create2DRectangle(5, 4, 7, 8);

        // check A and B overlap
        Assert.assertTrue(rectangleA.overlaps(rectangleB));
        Assert.assertEquals(1, rectangleA.getOverlap(rectangleB), 0);
        Assert.assertEquals(1, rectangleA.intersect(rectangleB).getArea(), 0);

        // check B and B overlap
        Assert.assertTrue(rectangleB.overlaps(rectangleB));
        Assert.assertEquals(rectangleB.getArea(), rectangleB.getOverlap(rectangleB), 0);
        Assert.assertEquals(rectangleB.getArea(), rectangleB.intersect(rectangleB).getArea(), 0);

        // check C and B overlap
        Assert.assertFalse(rectangleB.overlaps(rectangleC));
        Assert.assertEquals(0, rectangleB.getOverlap(rectangleC), 0);
        Assert.assertNull(rectangleB.intersect(rectangleC)); // no overlap -> null
    }

    @Test
    public void overlap3DTest() {
        // rectangle A and B overlap with overlap volume of 1, B and C don't overlap
        // A and C overlap with volume 0.125 (0.5 * 0.5 * 0.5)
        var rectangleA = create3DRectangle(0, 0, 0, 2, 2, 2);
        var rectangleB = create3DRectangle(3, 3, 3, 1, 1, 1);
        var rectangleC = create3DRectangle(0.5, -1, 0.5, -1, 0.5, -1);

        // check A and B overlap
        Assert.assertTrue(rectangleA.overlaps(rectangleB));
        Assert.assertEquals(1, rectangleA.getOverlap(rectangleB), 0);
        Assert.assertEquals(1, rectangleA.intersect(rectangleB).getArea(), 0);

        // check B and B overlap
        Assert.assertTrue(rectangleB.overlaps(rectangleB));
        Assert.assertEquals(rectangleB.getArea(), rectangleB.getOverlap(rectangleB), 0);
        Assert.assertEquals(rectangleB.getArea(), rectangleB.intersect(rectangleB).getArea(), 0);

        // check C and B overlap
        Assert.assertFalse(rectangleC.overlaps(rectangleB));
        Assert.assertEquals(rectangleC.getOverlap(rectangleB), 0, 0);
        Assert.assertNull(rectangleC.intersect(rectangleB));

        // check A and C overlap
        Assert.assertTrue(rectangleA.overlaps(rectangleC));
        Assert.assertEquals(0.125, rectangleA.getOverlap(rectangleC), 0);
        Assert.assertEquals(0.125, rectangleA.intersect(rectangleC).getArea(), 0);
    }

    @Test
    public void margin2DTest() {
        // margin of 3 on two sides and margin of 2.5 on two other sides -> total margin of 11
        var rectangle = create2DRectangle(3.5, 4, 1, 1);
        Assert.assertEquals(11, rectangle.getMargin(), 0);
    }

    @Test
    public void margin3DTest() {
        // two sides have area of 1, four sides have area of 2 -> total margin of 10
        var cube = create3DRectangle(0, 0, 0, 1, 1, 2);
        Assert.assertEquals(10, cube.getMargin(), 0);
    }
}
