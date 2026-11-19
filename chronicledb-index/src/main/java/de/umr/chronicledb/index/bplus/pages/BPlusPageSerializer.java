package de.umr.chronicledb.index.bplus.pages;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.KeyValue;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.OptionalLong;

public class BPlusPageSerializer<Key extends Comparable<Key>,Value> implements Serializer<BPlusPage<Key,Value>> {

    public static final int POINTER_SIZE = Long.BYTES;
    public static final int PAGE_HEADER_SIZE = Byte.BYTES + POINTER_SIZE + Integer.BYTES; // Discriminator; Pointer; Count


    private static final byte LEAF_PAGE = 1;
    private static final byte INDEX_PAGE = 2;

    private static final long NO_LINK_ID = -1;

    private final FixedSizeSerializer<Key> keySerializer;

    private final FixedSizeSerializer<Value> valueSerializer;

    public BPlusPageSerializer(FixedSizeSerializer<Key> keySerializer, FixedSizeSerializer<Value> valueSerializer) {
        this.keySerializer = keySerializer;
        this.valueSerializer = valueSerializer;
    }

    @Override
    public void serialize(BPlusPage<Key, Value> value, ByteBuffer target) throws BufferOverflowException {
        if ( value.isLeaf()) {
            target.put(LEAF_PAGE);
            serializeLeaf(value.asLeaf(), target);
        }
        else {
            target.put(INDEX_PAGE);
            serializeIndex(value.asIndex(), target);
        }
    }

    private void serializeIndex(BPlusIndexPage<Key,Value> value, ByteBuffer buffer) throws BufferOverflowException {
        buffer.putLong(value.getNextId().orElse(NO_LINK_ID));
        buffer.putInt(value.getEntryCount());
        for (var kv : value) {
            keySerializer.serialize(kv.getKey(), buffer);
            buffer.putLong(kv.getValue());
        }
    }

    private void serializeLeaf(BPlusLeafPage<Key,Value> value, ByteBuffer buffer) throws BufferOverflowException {
        buffer.putLong(value.getNextId().orElse(NO_LINK_ID));
        buffer.putInt(value.getEntryCount());
        for (var kv : value) {
            valueSerializer.serialize(kv,buffer);
        }
    }


    @Override
    public BPlusPage<Key, Value> deserialize(ByteBuffer src) throws BufferUnderflowException {
        byte b = src.get();
        switch (b) {
            case LEAF_PAGE:
                return deserializeLeaf(src);
            case INDEX_PAGE:
                return deserializeIndex(src);
            default:
                throw new IllegalArgumentException("Unsupported page type: " + b);
        }
    }

    private BPlusLeafPage<Key, Value> deserializeLeaf(ByteBuffer buffer) {
        long nextId = buffer.getLong();
        int count =  buffer.getInt();

        BPlusLeafPage<Key,Value> result = new BPlusLeafPage<>();
        if ( nextId != NO_LINK_ID )
            result.setNextId(OptionalLong.of(nextId));
        for ( int i = 0; i < count; i++ ) {
            result.getValues().add(valueSerializer.deserialize(buffer));
        }
        return result;
    }

    private BPlusIndexPage<Key, Value> deserializeIndex(ByteBuffer buffer) {
        long nextId = buffer.getLong();
        int count =  buffer.getInt();

        BPlusIndexPage<Key,Value> result = new BPlusIndexPage<>();
        if ( nextId != NO_LINK_ID )
            result.setNextId(OptionalLong.of(nextId));
        for ( int i = 0; i < count; i++ ) {
            result.getValues().add( new KeyValue<>(keySerializer.deserialize(buffer), buffer.getLong()));
        }
        return result;
    }
}
