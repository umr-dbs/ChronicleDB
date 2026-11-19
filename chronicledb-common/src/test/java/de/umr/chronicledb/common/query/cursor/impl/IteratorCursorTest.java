package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.Collections;

public class IteratorCursorTest extends AbstractCursorTest<Integer> {

    @Test
    public void simpleTest() throws IOException {
        try (var ic = createCursor().open() ) {
            Assert.assertTrue(ic.hasNext());
            Assert.assertEquals(5, ic.next().intValue());
            Assert.assertFalse(ic.hasNext());
        }
    }

    @Override
    protected Cursor<Integer> createCursor() {
        return new IteratorCursor<>(Collections.singleton(5).iterator());
    }
}