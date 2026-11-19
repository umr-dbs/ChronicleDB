package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

public abstract class AbstractCursorTest<T> {

    protected abstract Cursor<T> createCursor();

    @Test
    public void testIsOpen() throws IOException {
        try ( var c = createCursor() ) {
            Assert.assertFalse(c.isOpen());
            c.open();
            Assert.assertTrue(c.isOpen());
            c.close();
            Assert.assertFalse(c.isOpen());
        }
    }

    @Test
    public void testIsClosed() throws IOException {
        try ( var c = createCursor() ) {
            Assert.assertFalse(c.isClosed());
            c.open();
            Assert.assertFalse(c.isClosed());
            c.close();
            Assert.assertTrue(c.isClosed());
        }
    }


    @Test(expected =  IllegalStateException.class )
    public void testHasNextOnInitial() throws IOException {
        try ( var c = createCursor() ) {
            c.hasNext();
        }
    }

    @Test(expected =  IllegalStateException.class )
    public void testHasNextOnClosed() throws IOException {
        try ( var c = createCursor().open() ) {
            c.close();
            c.hasNext();
        }
    }

    @Test(expected =  IllegalStateException.class )
    public void testNextOnInitial() throws IOException {
        try ( var c = createCursor() ) {
            c.next();
        }
    }

    @Test(expected =  IllegalStateException.class )
    public void testNextOnClosed() throws IOException {
        try ( var c = createCursor().open() ) {
            c.close();
            c.next();
        }
    }
}
