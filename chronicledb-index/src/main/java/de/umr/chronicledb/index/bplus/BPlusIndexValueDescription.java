package de.umr.chronicledb.index.bplus;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.IndexValueDescription;

import java.nio.ByteBuffer;
import java.util.function.Function;

public class BPlusIndexValueDescription<Key extends Comparable<Key>, Value> extends IndexValueDescription<Key,Value> {

    public BPlusIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer, FixedSizeSerializer<Value> valueSerializer) {
        super(keyFunc, keySerializer, valueSerializer);
    }

    public BPlusIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer, FixedSizeSerializer<Value> valueSerializer, Function<ByteBuffer, Key> keyExtractor) {
        super(keyFunc, keySerializer, valueSerializer, keyExtractor);
    }

    @Override
    public FixedSizeSerializer<Value> getValueSerializer() {
        return (FixedSizeSerializer<Value>) super.getValueSerializer();
    }
}
