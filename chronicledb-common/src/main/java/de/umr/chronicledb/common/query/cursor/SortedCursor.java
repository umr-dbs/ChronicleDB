package de.umr.chronicledb.common.query.cursor;

/**
 * A cursor whose elements are returned in their natural order.
 * @param <T> The elements' type.
 */
public interface SortedCursor<T extends Comparable<T>> extends Cursor<T> {
}
