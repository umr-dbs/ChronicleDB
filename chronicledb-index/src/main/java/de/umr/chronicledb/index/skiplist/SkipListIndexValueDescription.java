package de.umr.chronicledb.index.skiplist;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import java.nio.ByteBuffer;
import java.util.function.Function;

/**
 * Extended {@link IndexValueDescription} for the {@link AbstractFrugalSkipList}. This
 * description contains the specification of the serialization.
 */
public class SkipListIndexValueDescription <Key extends Comparable<Key>, Value> extends IndexValueDescription<Key,Value> {

    /**
     * Creates a new SkipListIndexValueDescription instance
     *
     * @param keyFunc
     *            The function that extracts the index key from a given value.
     * @param keySerializer
     *            The serializer for index keys.
     * @param valueSerializer
     *            The value serializer.
     * @param keyExtractor
     *            Extractor that directly reads a key from a serialized value.
     */
    public SkipListIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer, Serializer<Value> valueSerializer, Function<ByteBuffer, Key> keyExtractor) {
        super(keyFunc, keySerializer, valueSerializer, keyExtractor);
    }

    /**
     * Creates a new SkipListIndexValueDescription instance
     *
     * @param keyFunc
     *            The function that extracts the index key from a given value.
     * @param keySerializer
     *            The serializer for index keys.
     * @param valueSerializer
     *            The value serializer.
     */
    public SkipListIndexValueDescription(Function<Value, Key> keyFunc, FixedSizeSerializer<Key> keySerializer, Serializer<Value> valueSerializer) {
        super(keyFunc, keySerializer, valueSerializer);
    }

}