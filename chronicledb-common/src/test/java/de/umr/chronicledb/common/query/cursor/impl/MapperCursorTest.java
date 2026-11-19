package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.Collections;

public class MapperCursorTest extends AbstractCursorTest<Integer> {

    @Test
    public void simpleTest() throws IOException {
        try ( var mc = createCursor().open() ){
            Assert.assertTrue(mc.hasNext());
            Assert.assertEquals(25, mc.next().intValue() );
            Assert.assertFalse(mc.hasNext());
        }
    }

    @Override
    protected Cursor<Integer> createCursor() {
        return new MapperCursor<>(Cursor.wrap(Collections.singleton(5).iterator()), x -> x*x );
    }
}