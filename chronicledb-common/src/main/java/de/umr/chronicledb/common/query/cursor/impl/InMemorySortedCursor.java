package de.umr.chronicledb.common.query.cursor.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.SortedCursor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Optional;

/**
 * A {@link SortedCursor} implementation consuming all elements of a source cursor and sorting them in memory on open.
 * @param <T> The elements' type.
 */
public class InMemorySortedCursor<T extends Comparable<T>> extends AbstractCursor<T> implements SortedCursor<T>  {

    private final Cursor<T> source;
    private Iterator<T> sorted;

    public InMemorySortedCursor(Cursor<T> source) {
        this.source = source;
    }

    @Override
    protected Optional<? extends T> computeNext() throws IOException {
        return sorted.hasNext() ? Optional.of(sorted.next()) : Optional.empty();
    }

    @Override
    protected Optional<? extends T> doOpen() throws IOException {
        source.open();
        if (source instanceof SortedCursor) {
            sorted = source;
        } else {
            ArrayList<T> elements = new ArrayList<>();
            source.forEachRemaining(elements::add);
            source.close();
            elements.sort(Comparator.naturalOrder());
            sorted = elements.iterator();
        }
        return computeNext();
    }

    @Override
    protected void doClose() throws IOException {
        source.close();
    }
}
