package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;

import java.io.Closeable;
import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.Iterator;

/**
 * Backing store of an {@link OutOfOrderStore} implementation.
 * @param <T> The value type.
 */
public interface OutOfOrderBackend<T> extends Closeable {

    /**
     * @return <code>true</code> if the store is empty, <code>false</code> otherwise
     */
    boolean isEmpty();

    /**
     * @return <code>true</code> if the store is open, <code>false</code> otherwise
     */
    boolean isOpen();

    /**
     * Appends the given element to the store.
     * @param element The element to append.
     * @return The physical offset of the element
     * @throws BufferOverflowException If the size of the element exceeds the remaining capacity.
     * @throws IOException On any error persisting the given element.
     */
    int append( T element ) throws BufferOverflowException,IOException;

    /**
     * Clears the store.
     * @throws IOException On any error persisting the changes.
     */
    void clear() throws IOException;

    /**
     * Retrieves the element at the given offset.
     * @param offset The offset of the element to retrieve.
     * @return The element at the given offset.
     * @throws IOException On any error reading the element.
     */
    T getFromOffset(int offset ) throws IOException;

    /**
     * Iterates all stored elements and their corresponding offsets.
     * @return All stored elements and their corresponding offsets.
     * @throws IOException On any I/O error reading the elements.
     */
    Iterator<ElementOffsetPair<T>> iterateWithOffsets() throws IOException;

    /**
     * Iterates all stored elements.
     * @return All stored elements.
     * @throws IOException On any I/O error reading the elements.
     */
    default Iterator<T> iterate() throws IOException {
        final var src = iterateWithOffsets();
        return new Iterator<T>() {
            @Override
            public boolean hasNext() {
                return src.hasNext();
            }

            @Override
            public T next() {
                return src.next().getElement();
            }
        };
    }
}
