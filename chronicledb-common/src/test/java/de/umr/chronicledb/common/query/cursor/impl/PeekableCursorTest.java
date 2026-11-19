package de.umr.chronicledb.common.query.cursor.impl;

import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.Collections;

public class PeekableCursorTest extends AbstractCursorTest<Integer> {

    @Test
    public void simpleTest() throws IOException {
        try (var pc = createCursor().open() ) {
            Assert.assertTrue(pc.hasNext());
            Assert.assertEquals(5, pc.peek().intValue());
            Assert.assertTrue(pc.hasNext());
            Assert.assertEquals(5, pc.next().intValue());
            Assert.assertFalse(pc.hasNext());
        }
    }

    @Override
    protected PeekableCursor<Integer> createCursor() {
        return PeekableCursor.wrap(new IteratorCursor<>(Collections.singleton(5).iterator()));
    }
}