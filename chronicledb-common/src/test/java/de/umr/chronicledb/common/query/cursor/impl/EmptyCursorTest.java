package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

public class EmptyCursorTest extends AbstractCursorTest<Integer> {

    @Test
    public void simpleTest() throws IOException {
        try (var ic = createCursor().open() ) {
            Assert.assertFalse(ic.hasNext());
        }
    }

    @Override
    protected Cursor<Integer> createCursor() {
        return new EmptyCursor<>();
    }
}