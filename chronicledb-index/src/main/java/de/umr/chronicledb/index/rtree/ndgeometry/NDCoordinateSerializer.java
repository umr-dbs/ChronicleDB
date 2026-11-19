package de.umr.chronicledb.index.rtree.ndgeometry;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

public class NDCoordinateSerializer implements FixedSizeSerializer<NDCoordinate> {

    int dimension;

    public NDCoordinateSerializer(int dimension){
        this.dimension = dimension;
    }

    @Override
    public int getSerializedSize() {
        return dimension * Double.BYTES;
    }

    @Override
    public void serialize(NDCoordinate value, ByteBuffer target) throws BufferOverflowException {
        for(int i = 0; i < value.getDimension(); i++){
            target.putDouble(value.getOrdinate(i));
        }
    }

    @Override
    public NDCoordinate deserialize(ByteBuffer src) throws BufferUnderflowException {
        double[] values = new double[dimension];
        for(int i = 0;  i < dimension; i++){
            values[i] = src.getDouble();
        }
        return new NDCoordinate(values);
    }

    public static NDCoordinate deserializeStatic(ByteBuffer src, int dimension) throws BufferUnderflowException {
        double[] values = new double[dimension];
        for(int i = 0;  i < dimension; i++){
            values[i] = src.getDouble();
        }
        return new NDCoordinate(values);
    }

    public static void serializeStatic(NDCoordinate value, ByteBuffer target) throws BufferOverflowException {
        for(int i = 0; i < value.getDimension(); i++){
            target.putDouble(value.getOrdinate(i));
        }
    }
}
