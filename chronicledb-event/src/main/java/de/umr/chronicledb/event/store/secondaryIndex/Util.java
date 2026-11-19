package de.umr.chronicledb.event.store.secondaryIndex;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.primitives.*;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.schema.Attribute;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

public final class Util {

    private Util() {}

    public static FixedSizeSerializer<?> getKeySerializer(Attribute attribute) {
        switch (attribute.getType()) {
            case BOOLEAN: return BooleanSerializer.INSTANCE;
            case BYTE: return ByteSerializer.INSTANCE;
            case SHORT: return ShortSerializer.INSTANCE;
            case INTEGER: return IntSerializer.INSTANCE;
            case LONG: return LongSerializer.INSTANCE;
            case FLOAT: return FloatSerializer.INSTANCE;
            case DOUBLE: return DoubleSerializer.INSTANCE;
            default:
                throw new IllegalArgumentException("Unsupported key-type: " + attribute.getType());
        }
    }

    public static FixedSizeSerializer<? extends SecondaryIndexEntry<?>> getEntrySerializer(Attribute attribute) {
        switch (attribute.getType()) {
            case BOOLEAN: return BOOLEAN_ENTRY_SERIALIZER;
            case BYTE: return BYTE_ENTRY_SERIALIZER;
            case SHORT: return SHORT_ENTRY_SERIALIZER;
            case INTEGER: return INT_ENTRY_SERIALIZER;
            case LONG: return LONG_ENTRY_SERIALIZER;
            case FLOAT: return FLOAT_ENTRY_SERIALIZER;
            case DOUBLE: return DOUBLE_ENTRY_SERIALIZER;
            default:
                throw new IllegalArgumentException("Unsupported key-type: " + attribute.getType());
        }
    }

    public  final static class EntrySerializer<K extends Comparable<K>> implements FixedSizeSerializer<SecondaryIndexEntry<K>> {

        private final FixedSizeSerializer<K> keySerializer;

        public EntrySerializer(FixedSizeSerializer<K> keySerializer) {
            this.keySerializer = keySerializer;
        }

        @Override
        public int getSerializedSize() {
            return keySerializer.getSerializedSize() +
                    Long.BYTES + // timestamp
                    Long.BYTES + // systemtime
                    Long.BYTES + Integer.BYTES; // TID
        }

        @Override
        public void serialize(SecondaryIndexEntry<K> value, ByteBuffer target) throws BufferOverflowException {
            keySerializer.serialize(value.getKey(), target);
            target.putLong(value.getTimestamp());
            target.putLong(value.getSystemTime());
            target.putLong(value.getTid().getBlockId());
            target.putInt(value.getTid().getIndex());
        }

        @Override
        public SecondaryIndexEntry<K> deserialize(ByteBuffer src) throws BufferUnderflowException {
            return new SecondaryIndexEntry<>(
               keySerializer.deserialize(src),
               src.getLong(),
               src.getLong(),
               new TID(src.getLong(), src.getInt())
            );
        }
    }


    // Entries
    public static final FixedSizeSerializer<SecondaryIndexEntry<Boolean>> BOOLEAN_ENTRY_SERIALIZER = new EntrySerializer<>(BooleanSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Byte>> BYTE_ENTRY_SERIALIZER = new EntrySerializer<>(ByteSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Short>> SHORT_ENTRY_SERIALIZER = new EntrySerializer<>(ShortSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Integer>> INT_ENTRY_SERIALIZER = new EntrySerializer<>(IntSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Long>> LONG_ENTRY_SERIALIZER = new EntrySerializer<>(LongSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Float>> FLOAT_ENTRY_SERIALIZER = new EntrySerializer<>(FloatSerializer.INSTANCE);
    public static final FixedSizeSerializer<SecondaryIndexEntry<Double>> DOUBLE_ENTRY_SERIALIZER = new EntrySerializer<>(DoubleSerializer.INSTANCE);
}
