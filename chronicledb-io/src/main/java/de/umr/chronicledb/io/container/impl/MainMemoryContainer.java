package de.umr.chronicledb.io.container.impl;

import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.impl.PseudoBlockFactory;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

public class MainMemoryContainer implements Container {


    private long nextId = 0;
    private PseudoBlockFactory blockFactory = new PseudoBlockFactory();


    public MainMemoryContainer() {
    }

    @Override
    public void close() throws IOException {
    }

    @Override
    public boolean isOpen() {
        return true;
    }

    @Override
    public void delete() throws IOException, IllegalStateException {
        nextId = 0;
    }

    @Override
    public long reserve() throws IllegalStateException, IOException {
        return nextId++;
    }

    @Override
    public void update(long id, Block value) throws IllegalStateException, IOException {
    }

    @Override
    public boolean contains(long id) throws IllegalStateException, IOException {
        return false;
    }

    @Override
    public boolean isUpdateable(long id) throws IllegalStateException, IOException {
        return true;
    }

    @Override
    public Optional<Block> get(long id) throws IllegalStateException, IOException {
        return Optional.of(blockFactory.create(0));
    }

    @Override
    public void remove(long id) throws IllegalStateException, IOException {
    }

    @Override
    public Iterator<Long> getIds() throws IOException {
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return false;
            }

            @Override
            public Long next() {
                return 0L;
            }
        };
    }
}
