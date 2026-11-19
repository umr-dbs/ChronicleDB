package de.umr.chronicledb.common.util;

import java.util.NoSuchElementException;
import java.util.Objects;

public class Mutable<T> {

    private T content;

    public Mutable() {
    }

    public Mutable(T content) {
        this.content = content;
    }

    public void set(T content) {
        this.content = content;
    }

    public void reset() {
        this.content = null;
    }

    public T get() {
        return content;
    }

    public T getOrThrow() throws NoSuchElementException {
        if ( content == null )
            throw new NoSuchElementException("Nothing stored in this Mutable.");
        else
            return content;
    }

    public boolean isEmpty() {
        return this.content == null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Mutable<?> mutable = (Mutable<?>) o;
        return Objects.equals(content, mutable.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(content);
    }

    @Override
    public String toString() {
        return "Mutable(" + content + ')';
    }
}
