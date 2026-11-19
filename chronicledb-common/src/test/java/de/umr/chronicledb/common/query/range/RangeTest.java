package de.umr.chronicledb.common.query.range;

import org.junit.Assert;
import org.junit.Test;

public class RangeTest {

    @Test
    public void testContainsRange() {
        Range<Long> r1 = new Range<>(0L,1L,true,true);
        Range<Long> r2 = new Range<>(0L,1L,true,true);

        Assert.assertTrue(r1.contains(r2));
        Assert.assertTrue(r2.contains(r1));

        r2 = new Range<>(0L,1L,true,false);

        Assert.assertTrue(r1.contains(r2));
        Assert.assertFalse(r2.contains(r1));

        r2 = new Range<>(0L,1L,false,true);

        Assert.assertTrue(r1.contains(r2));
        Assert.assertFalse(r2.contains(r1));

        r2 = new Range<>(0L,1L,false,false);

        Assert.assertTrue(r1.contains(r2));
        Assert.assertFalse(r2.contains(r1));

        r1 = new Range<>(0L,1L,false,false);
        r2 = new Range<>(0L,1L,false,false);
        Assert.assertTrue(r1.contains(r2));
        Assert.assertTrue(r2.contains(r1));
    }

    @Test
    public void testContainsValue() {
        Range<Long> r = new Range<>(0L,2L,false,false);

        Assert.assertTrue(r.contains(1L));
        Assert.assertFalse(r.contains(0L));
        Assert.assertFalse(r.contains(2L));

        r = new Range<>(0L,2L,true,true);

        Assert.assertTrue(r.contains(1L));
        Assert.assertTrue(r.contains(0L));
        Assert.assertTrue(r.contains(2L));

    }

    @Test
    public void testIsLeftOfRange() {
        Range<Long> r1 = new Range<>(0L,2L,false,false);
        Range<Long> r2 = new Range<>(2L,4L,false,false);

        Assert.assertTrue(r1.isLeftOf(r2));
        Assert.assertFalse(r2.isLeftOf(r1));

        r1 = new Range<>(0L,2L,false,true);
        r2 = new Range<>(2L,4L,false,false);
        Assert.assertTrue(r1.isLeftOf(r2));
        Assert.assertFalse(r2.isLeftOf(r1));

        r1 = new Range<>(0L,2L,false,true);
        r2 = new Range<>(2L,4L,true,false);
        Assert.assertFalse(r1.isLeftOf(r2));
        Assert.assertFalse(r2.isLeftOf(r1));
    }

    @Test
    public void testIsLeftOfValue() {
        Range<Long> r = new Range<>(0L,2L,false,false);
        Assert.assertTrue(r.isLeftOf(3L));
        Assert.assertTrue(r.isLeftOf(2L));
        Assert.assertFalse(r.isLeftOf(1L));
        Assert.assertFalse(r.isLeftOf(0L));
        Assert.assertFalse(r.isLeftOf(-1L));

        r = new Range<>(0L,2L,false,true);
        Assert.assertTrue(r.isLeftOf(3L));
        Assert.assertFalse(r.isLeftOf(2L));
        Assert.assertFalse(r.isLeftOf(1L));
        Assert.assertFalse(r.isLeftOf(0L));
        Assert.assertFalse(r.isLeftOf(-1L));
    }

    @Test
    public void testIsRightOfRange() {
        Range<Long> r1 = new Range<>(2L,4L,false,false);
        Range<Long> r2 = new Range<>(0L,2L,false,false);

        Assert.assertTrue(r1.isRightOf(r2));
        Assert.assertFalse(r2.isRightOf(r1));

        r1 = new Range<>(2L,4L,false,false);
        r2 = new Range<>(0L,2L,false,true);
        Assert.assertTrue(r1.isRightOf(r2));
        Assert.assertFalse(r2.isRightOf(r1));

        r1 = new Range<>(2L,4L,true,false);
        r2 = new Range<>(0L,2L,false,true);
        Assert.assertFalse(r1.isRightOf(r2));
        Assert.assertFalse(r2.isRightOf(r1));
    }

    @Test
    public void testIsRightOfValue() {
        Range<Long> r = new Range<>(0L,2L,false,false);
        Assert.assertTrue(r.isRightOf(-1L));
        Assert.assertTrue(r.isRightOf(0L));
        Assert.assertFalse(r.isRightOf(1L));
        Assert.assertFalse(r.isRightOf(2L));
        Assert.assertFalse(r.isRightOf(3L));

        r = new Range<>(0L,2L,true,false);
        Assert.assertTrue(r.isRightOf(-1L));
        Assert.assertFalse(r.isRightOf(0L));
        Assert.assertFalse(r.isRightOf(1L));
        Assert.assertFalse(r.isRightOf(2L));
        Assert.assertFalse(r.isRightOf(3L));
    }

    @Test
    public void isDisjointTo() {
        Range<Long> r1 = new Range<>(2L,4L,false,false);
        Range<Long> r2 = new Range<>(0L,2L,false,false);

        Assert.assertTrue(r1.isDisjointTo(r2));
        Assert.assertTrue(r2.isDisjointTo(r1));

        r1 = new Range<>(2L,4L,true,false);
        r2 = new Range<>(0L,2L,false,false);

        Assert.assertTrue(r1.isDisjointTo(r2));
        Assert.assertTrue(r2.isDisjointTo(r1));

        r1 = new Range<>(2L,4L,true,false);
        r2 = new Range<>(0L,2L,false,true);

        Assert.assertFalse(r1.isDisjointTo(r2));
        Assert.assertFalse(r2.isDisjointTo(r1));

        r1 = new Range<>(1L,3L,false,false);
        r2 = new Range<>(0L,2L,false,false);

        Assert.assertFalse(r1.isDisjointTo(r2));
        Assert.assertFalse(r2.isDisjointTo(r1));

        r1 = new Range<>(1L,3L,false,false);
        r2 = new Range<>(0L,4L,false,false);

        Assert.assertFalse(r1.isDisjointTo(r2));
        Assert.assertFalse(r2.isDisjointTo(r1));
    }

    @Test
    public void overlaps() {
        Range<Long> r1 = new Range<>(2L,4L,false,false);
        Range<Long> r2 = new Range<>(0L,2L,false,false);

        Assert.assertFalse(r1.overlaps(r2));
        Assert.assertFalse(r2.overlaps(r1));

        r1 = new Range<>(2L,4L,true,false);
        r2 = new Range<>(0L,2L,false,false);

        Assert.assertFalse(r1.overlaps(r2));
        Assert.assertFalse(r2.overlaps(r1));

        r1 = new Range<>(2L,4L,true,false);
        r2 = new Range<>(0L,2L,false,true);

        Assert.assertTrue(r1.overlaps(r2));
        Assert.assertTrue(r2.overlaps(r1));

        r1 = new Range<>(1L,3L,false,false);
        r2 = new Range<>(0L,2L,false,false);

        Assert.assertTrue(r1.overlaps(r2));
        Assert.assertTrue(r2.overlaps(r1));

        r1 = new Range<>(1L,3L,false,false);
        r2 = new Range<>(0L,4L,false,false);

        Assert.assertTrue(r1.overlaps(r2));
        Assert.assertTrue(r2.overlaps(r1));
    }
}