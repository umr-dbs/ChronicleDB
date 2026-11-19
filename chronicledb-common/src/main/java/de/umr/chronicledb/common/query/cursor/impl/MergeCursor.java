package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;

import java.io.IOException;
import java.util.NoSuchElementException;
import java.util.function.Function;

public class MergeCursor<K extends Comparable<K>, V> implements Cursor<V> {
    private final Cursor<V> a, b;
    private V nextA, nextB;
    private final Function<V, K> keyFunction;

    /**
     * Combines two sorted cursors into one sorted cursor. In case of duplicate keys, cursor a's element is chosen first.
     *
     * @param a The first cursor to merge
     * @param b The second cursor to merge
     */
    public MergeCursor(Cursor<V> a, Cursor<V> b, Function<V, K> keyFunction) {
        this.a = a;
        this.b = b;
        this.keyFunction = keyFunction;
    }

    @Override
    public Cursor<V> open() throws IOException {
        a.open();
        b.open();
        nextA = a.hasNext() ? a.next() : null;
        nextB = b.hasNext() ? b.next() : null;
        return this;
    }

    @Override
    public boolean isOpen() {
        return a.isOpen();
    }

    @Override
    public boolean isClosed() {
        return a.isClosed();
    }

    @Override
    public void close() throws IOException {
        a.close();
        b.close();
    }

    @Override
    public boolean hasNext() {
        return nextA != null || nextB != null;
    }

    @Override
    public V next() {
        V element;
        if (nextA == null) {
            element = nextB;
            nextB = b.hasNext() ? b.next() : null;
        } else if (nextB == null) {
            element = nextA;
            nextA = a.hasNext() ? a.next() : null;
        } else {
            if (keyFunction.apply(nextA).compareTo(keyFunction.apply(nextB)) <= 0) {
                element = nextA;
                nextA = a.hasNext() ? a.next() : null;
            } else {
                element = nextB;
                nextB = b.hasNext() ? b.next() : null;
            }
        }
        if (element == null) throw new NoSuchElementException();
        return element;
    }
}
