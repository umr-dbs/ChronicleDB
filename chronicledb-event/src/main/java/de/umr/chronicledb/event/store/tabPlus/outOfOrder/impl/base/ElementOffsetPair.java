package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Represents an arbitrary element and its offset within
 * a file.
 * @param <E> The element type.
 */
@Data
@AllArgsConstructor
public final class ElementOffsetPair<E> {

    private final E element;
    private final int offset;
}
