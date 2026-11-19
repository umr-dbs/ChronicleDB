package de.umr.chronicledb.index.skiplist.pages;


import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.SkipListIndexValueDescription;
import de.umr.chronicledb.index.skiplist.base.SkipListConfig;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.Getter;
import lombok.Setter;

import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.util.*;

public class FrugalPage<Key extends Comparable<Key>, Value> extends SkipListPage<Key, Value> {

    /**
     * The cache for already deserialized values
     */
    List<FrugalCacheEntry<Value>> cache;


    protected FrugalPage(SkipListConfig<Key, Value> config, Block block, ByteBuffer bytes) {
        super(block, bytes);
        cache = new ArrayList<>(256);
        bytes.position(OFFSET_DATA_START);
        final int ec = super.getEntryCount();
        for (int i = 0; i < ec; i++) {
            final int offset = bytes.position();
            final long prevId = bytes.getLong();
            final int prevOffset = bytes.getInt();
            final long prevFrugalId = bytes.getLong();
            final int prevFrugalOffset = bytes.getInt();
            final long nextId = bytes.getLong();
            final int nextOffset = bytes.getInt();

            final Value value = config.getValueDescription().getValueSerializer().deserialize(bytes);

            cache.add(new FrugalCacheEntry<>(offset, value,
                    new TID(prevId, prevOffset), new TID(prevFrugalId, prevFrugalOffset), new TID(nextId, nextOffset)));
        }
    }

    /**
     * Copy constructor, internal use only. The resulting instances takes
     * ownership of the block.
     *
     * @param block The block containing a copy of cpy's binary representation.
     * @param cpy   The page that is copied.
     */
    private FrugalPage(Block block, ByteBuffer bytes, FrugalPage<Key, Value> cpy) {
        super(block, bytes);
        this.cache = new ArrayList<>(cpy.cache);
        this.bytes.position(cpy.bytes.position());
        this.bytes.limit(cpy.bytes.limit());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public SkipListPage<Key, Value> copy(BlockFactory bf) {
        Block src = getBlock();
        Block cpy = bf.create(src.getSize());
        ByteBuffer cpyBytes = cpy.getBytes();
        cpyBytes.put(src.getBytes());
        return new FrugalPage<>(cpy, cpyBytes, this);
    }


    /**
     * {@inheritDoc}
     */
    @Override
    protected int getMinimumCapacity(SkipListIndexValueDescription<Key, Value> desc) {
        return bytes.position();
    }


    @Override
    public Optional<Key> getMaxKey(SkipListIndexValueDescription<Key, Value> desc) {
        if (cache.isEmpty())
            return Optional.empty();
        else
            return Optional.of(desc.getKeyFunc().apply(cache.get(cache.size() - 1).getValue()));
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public int getEntryCount() {
        return cache.size();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Block getBlock() {
        setEntryCount(cache.size());
        return super.getBlock();
    }

    public Optional<CacheEntry<Value>> getEntry(int index) {
        assert index >= 0;
        if (index >= cache.size())
            return Optional.empty();
        return Optional.of(cache.get(index));
    }

    public Optional<Value> getEntryValue(int index) {
        assert index >= 0;
        if (index >= cache.size())
            return Optional.empty();
        return Optional.of(cache.get(index).getValue());
    }

    public void updateEntry(int index, CacheEntry<Value> entry) {
        assert index >= 0;
        if (index >= cache.size())
            return;
        cache.set(index, (FrugalCacheEntry<Value>) entry);
    }

    /**
     * Appends the given value to this page if possible (i.e., sufficient space
     * is present). No checks on the correct order are applied. The caller is
     * responsible for maintaining the correct key-order.
     *
     * @param value The value to append.
     * @param desc  The value description.
     * @return On success, the result contains the index within this page of the
     * appended value.
     */
    public Optional<Map.Entry<Integer, CacheEntry<Value>>> append(Value value, IndexValueDescription<Key, Value> desc, TID previous, TID frugalPointer) {

        final int offset = bytes.position();

        try {

            if (previous != null) {
                bytes.putLong(previous.getBlockId());
                bytes.putInt(previous.getIndex());
            } else {
                bytes.putLong(-1);
                bytes.putInt(-1);
            }

            if (frugalPointer != null) {
                bytes.putLong(frugalPointer.getBlockId());
                bytes.putInt(frugalPointer.getIndex());
            } else {
                bytes.putLong(-1);
                bytes.putInt(-1);
            }

            //next pointer
            bytes.putLong(-1);
            bytes.putInt(-1);

            desc.getValueSerializer().serialize(value, bytes);

            FrugalCacheEntry<Value> entry = new FrugalCacheEntry<>(offset, value, previous, frugalPointer, null);
            cache.add(entry);

            return Optional.of(new AbstractMap.SimpleEntry<>(cache.size() - 1, entry));
        } catch (BufferOverflowException oe) {
            bytes.position(offset);
            return Optional.empty();
        }
    }

    public void updateNextPointer(TID current, TID next) {

        CacheEntry<Value> v = this.getEntry(current.getIndex()).get();

        ByteBuffer b = this.getBlock().getBytes();
        int originalOffset = bytes.position();
        b.position(v.getOffset() + OFFSET_DATA_NEXT_POS);
        b.putLong(next.getBlockId());
        b.putInt(next.getIndex());
        b.position(originalOffset);
        v.setNext(next);
        this.updateEntry(current.getIndex(), v);
    }

    /**
     * Summarizes a stored value and its position in the binary representation
     * of this Page.
     */
    @Getter
    public static final class FrugalCacheEntry<Value> extends CacheEntry<Value> {

        /**
         * The position of the serialized value within the enclosing page's
         * binary representation.
         * -- GETTER --
         *
         * @return The position of the serialized value within the enclosing
         * page's binary representation.
         */
        private final int offset;

        /**
         * Pointer to the previous event.
         */
        private final TID prev;

        /**
         * Previous frugal pointer.
         */
        @Setter
        private TID frugalPrev;

        /**
         * Pointer to the next event.
         */
        @Setter
        private TID next;

        /**
         * The value.
         */
        private final Value value;

        /**
         * Creates a new CacheEntry instance
         *
         * @param offset The position of the serialized value within the enclosing
         *               page's binary representation.
         * @param value  The value.
         * @param prev   The address of the previous event from the same timeseries
         */
        public FrugalCacheEntry(int offset, Value value, TID prev, TID frugalPrev, TID next) {
            this.offset = offset;
            this.value = value;
            this.prev = prev;
            this.frugalPrev = frugalPrev;
            this.next = next;
        }

        public TID getFrugalPrev() {
            if (frugalPrev == null || frugalPrev.getBlockId() == -1)
                return null;
            return frugalPrev;
        }

        @Override
        public TID getPrev() {
            if (prev == null || prev.getBlockId() == -1)
                return null;
            return prev;
        }

        @Override
        public TID getNext() {
            if (next == null || next.getBlockId() == -1)
                return null;
            return next;
        }

    }
}