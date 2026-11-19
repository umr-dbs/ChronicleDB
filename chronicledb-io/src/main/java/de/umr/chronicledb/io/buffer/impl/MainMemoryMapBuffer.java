package de.umr.chronicledb.io.buffer.impl;

import de.umr.chronicledb.io.buffer.Buffer;
import de.umr.chronicledb.io.util.BulkOperationIOException;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;


public class MainMemoryMapBuffer<Key, Value> implements Buffer<Key, Value> {

    private final Map<Key, Value> data = new HashMap<>();

    private boolean open = true;

    @Override
    public Optional<Managed<Key, Value>> get(Key key) throws IllegalStateException, IOException {
        ensureOpen();
        if (!data.containsKey(key)) return Optional.empty();
        return Optional.of(new Entry(key));
    }

    @Override
    public Optional<ReadOnly<Key, Value>> getReadOnlyInstance(Key key) throws IllegalStateException, IOException {
        ensureOpen();
        if (!data.containsKey(key)) return Optional.empty();
        return Optional.of(new Entry(key));
    }

    @Override
    public Optional<Writable<Key, Value>> getWritableInstance(Key key) throws IllegalStateException, IOException {
        ensureOpen();
        if (!data.containsKey(key)) return Optional.empty();
        return Optional.of(new Entry(key));
    }

    @Override
    public Managed<Key, Value> attach(Key key, Value value, boolean flush) throws IllegalStateException, IOException {
        ensureOpen();
        if (data.containsKey(key)) {
            throw new IllegalStateException(String.format("Key already exists: %s", key));
        }
        data.put(key, value);
        return new Entry(key);
    }

    @Override
    public void flush(Key key) throws IllegalStateException, IOException {
        ensureOpen();
    }

    @Override
    public void flush() throws IllegalStateException, BulkOperationIOException {
        ensureOpen();
    }

    @Override
    public int getCapacity() throws IllegalStateException {
        ensureOpen();
        return Integer.MAX_VALUE;
    }

    @Override
    public int getUsedCapacity() throws IllegalStateException {
        ensureOpen();
        return data.size();
    }

    @Override
    public int getRemainingCapacity() throws IllegalStateException {
        ensureOpen();
        return Integer.MAX_VALUE;
    }

    @Override
    public void close() throws IllegalStateException, BulkOperationIOException {
        open = false;
        data.clear();
    }

    @Override
    public boolean isOpen() {
        return open;
    }


    private void ensureOpen() {
        if (!open) throw new IllegalStateException("Buffer is closed.");
    }

    private final class Entry implements Managed<Key, Value>, ReadOnly<Key, Value>, Writable<Key, Value> {

        private final Key key;
        private boolean closed  = false;
        private boolean deleted = false;

        Entry(Key key) {
            this.key = key;
        }

        @Override
        public Key getKey() {
            return key;
        }

        @Override
        public boolean isOpen() {
            return !closed;
        }

        @Override
        public boolean isDeleted() {
            return deleted;
        }

        /** No-throws: satisfies the narrowed signature in {@link Managed}. */
        @Override
        public void close() {
            closed = true;
        }

        @Override
        public Value getValue() throws IllegalStateException {
            ensureValid();
            return data.get(key);
        }

        @Override
        public <T> T get(Function<Value, T> action) throws IllegalStateException {
            ensureValid();
            return action.apply(data.get(key));
        }

        @Override
        public void readOnly(Consumer<Value> action) throws IllegalStateException {
            ensureValid();
            action.accept(data.get(key));
        }


        @Override
        public void modify(ModifcationFunction<Value> action) throws IllegalStateException, IOException {
            ensureValid();
            Value current = data.get(key);
            ModResult<Value> result = action.apply(current);
            switch (result.getChangeType()) {
                case MODIFIED:
                    break;
                case REPLACED:
                    data.put(key, result.getValue());
                    break;
                case DELETED:
                    data.remove(key);
                    deleted = true;
                    break;
                case UNMODIFIED:
                    break;
            }
        }

        @Override
        public void replace(Value value) throws IllegalStateException, IOException {
            ensureValid();
            data.put(key, value);
        }

        @Override
        public void delete() throws IllegalStateException, IOException {
            ensureValid();
            data.remove(key);
            deleted = true;
        }


        private void ensureValid() {
            if (closed)  throw new IllegalStateException("Entry is already closed.");
            if (deleted) throw new IllegalStateException("Entry was deleted.");
        }
    }
}
