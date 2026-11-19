package de.umr.chronicledb.index.rtree.pages;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.rtree.ndgeometry.NDCoordinateSerializer;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangleSerializer;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.function.Function;

public class RTreePageSerializer<Value> implements Serializer<RTreePage<Value>> {

    public static final int POINTER_SIZE = Long.BYTES;
    public static final int PAGE_HEADER_SIZE = Byte.BYTES + Integer.BYTES; // Discriminator; Count

    private static final byte LEAF_PAGE = 1;
    private static final byte INDEX_PAGE = 2;
    private static final byte RR_LEAF_PAGE = 3;
    private static final byte RR_INDEX_PAGE = 4;

    private final NDRectangleSerializer rectSerializer;

    private final FixedSizeSerializer<Value> valueSerializer;
    private final Function<Value, NDRectangle> keyFunc;

    public RTreePageSerializer(int dimension, FixedSizeSerializer<Value> valueSerializer, Function<Value, NDRectangle> keyFunc) {
        this.valueSerializer = valueSerializer;
        this.rectSerializer = new NDRectangleSerializer(dimension);
        this.keyFunc = keyFunc;
    }

    @Override
    public void serialize(RTreePage<Value> value, ByteBuffer target) throws BufferOverflowException {
        if (value.isLeaf()) {
            if (value.getCenter() != null){
                target.put(RR_LEAF_PAGE);
                serializeLeaf(value.asLeaf(), target);
                NDCoordinateSerializer.serializeStatic(value.getCenter(), target);
            } else {
                target.put(LEAF_PAGE);
                serializeLeaf(value.asLeaf(), target);
            }
        }
        else {
            if(value.getCenter() != null){
                target.put(RR_INDEX_PAGE);
                serializeIndex(value.asIndex(), target);
                NDCoordinateSerializer.serializeStatic(value.getCenter(), target);
            } else {
                target.put(INDEX_PAGE);
                serializeIndex(value.asIndex(), target);
            }
        }
    }

    private void serializeIndex(RTreeIndexPage<Value> value, ByteBuffer target) {
        target.putInt(value.getEntryCount());
        for (KeyValue<NDRectangle, Long> kv : value) {
            rectSerializer.serialize(kv.getKey(), target);
            target.putLong(kv.getValue());
        }
    }

    public void serializeLeaf(RTreeLeafPage<Value> value, ByteBuffer target) {
        target.putInt(value.getEntryCount());
        for (Value entry : value) {
            valueSerializer.serialize(entry, target);
        }
    }

    @Override
    public RTreePage<Value> deserialize(ByteBuffer src) throws BufferUnderflowException {
        byte b = src.get();
        switch (b) {
            case LEAF_PAGE:
                return deserializeLeaf(src);
            case INDEX_PAGE:
                return deserializeIndex(src);
            case RR_LEAF_PAGE:
                RTreeLeafPage<Value> leafPage = deserializeLeaf(src);
                leafPage.setCenter(NDCoordinateSerializer.deserializeStatic(src, leafPage.getRectangle().getDimension()));
                return leafPage;
            case RR_INDEX_PAGE:
                RTreeIndexPage<Value> indexPage = deserializeIndex(src);
                indexPage.setCenter(NDCoordinateSerializer.deserializeStatic(src, indexPage.getRectangle().getDimension()));
                return indexPage;
            default:
                throw new IllegalArgumentException("Unsupported page type: " + b);
        }
    }

    private RTreeIndexPage<Value> deserializeIndex(ByteBuffer src) {
        int count =  src.getInt();
        RTreeIndexPage<Value> result = new RTreeIndexPage<>();
        for (int i = 0; i < count; i++) {
            NDRectangle readGeometry = rectSerializer.deserialize(src);
            Long readAddress = src.getLong();
            result.insert(readAddress, readGeometry);
        }
        return result;
    }

    private RTreeLeafPage<Value> deserializeLeaf(ByteBuffer src) {
        int count = src.getInt();
        RTreeLeafPage<Value> result = new RTreeLeafPage<>();;
        for (int i = 0; i < count; i++) {
            Value readValue = valueSerializer.deserialize(src);
            result.insert(readValue, keyFunc.apply(readValue));
        }
        return result;
    }
}
