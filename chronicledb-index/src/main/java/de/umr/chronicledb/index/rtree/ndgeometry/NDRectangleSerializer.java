package de.umr.chronicledb.index.rtree.ndgeometry;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

public class NDRectangleSerializer implements FixedSizeSerializer<NDRectangle> {

    int numberDimension;

    public NDRectangleSerializer(int dimension){
        this.numberDimension = dimension;
    }


    @Override
    public void serialize(NDRectangle value, ByteBuffer target) throws BufferOverflowException {
        NDCoordinateSerializer.serializeStatic(value.getCoordinates()[0], target);
        NDCoordinateSerializer.serializeStatic(value.getCoordinates()[1], target);
    }

    @Override
    public NDRectangle deserialize(ByteBuffer src) throws BufferUnderflowException {
        return new NDRectangle(new NDCoordinate[]{
                NDCoordinateSerializer.deserializeStatic(src, numberDimension),
                NDCoordinateSerializer.deserializeStatic(src, numberDimension)
        });
    }

    public static NDRectangleSerializer createSerializer(int numberDimension){
        return new NDRectangleSerializer(numberDimension);
    }


    @Override
    public int getSerializedSize() {
        return numberDimension * Double.BYTES * 2;
    }
}
