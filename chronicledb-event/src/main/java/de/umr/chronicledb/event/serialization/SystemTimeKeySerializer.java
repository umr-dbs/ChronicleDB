package de.umr.chronicledb.event.serialization;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.event.SystemTimeKey;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

public class SystemTimeKeySerializer implements FixedSizeSerializer<SystemTimeKey> {

    public static final SystemTimeKeySerializer INSTANCE = new SystemTimeKeySerializer();

    @Override
    public int getSerializedSize() {
        return 2* Long.BYTES;
    }

    @Override
    public void serialize(SystemTimeKey value, ByteBuffer target) throws BufferOverflowException {
        target.putLong(value.getTimestamp()).putLong(value.getSystemTime());
    }

    @Override
    public SystemTimeKey deserialize(ByteBuffer src) throws BufferUnderflowException {
        return new SystemTimeKey(src.getLong(),src.getLong());
    }
}
