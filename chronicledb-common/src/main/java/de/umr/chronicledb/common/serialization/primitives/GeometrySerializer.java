package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.CoordinateSequence;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.impl.CoordinateArraySequence;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.Constants;

public final class GeometrySerializer implements Serializer<Geometry> {

	public static final GeometrySerializer			INSTANCE		= new GeometrySerializer();

	private static final BufferOverflowException	OVERFLOW		= new BufferOverflowException();
	private static final byte						TYPE_POINT		= 1;
	private static final byte						TYPE_LINESTRING	= 2;
	private static final byte						TYPE_POLYGON	= 4;
	private static final byte						EMPTY			= (byte) (1 << 7);

	private final GeometryFactory					factory;

	/**
	 * Creates a new GeometrySerializer instance
	 */
	public GeometrySerializer() {
		this.factory = new GeometryFactory();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(Geometry value, ByteBuffer target) throws BufferOverflowException {
		if ( value instanceof Point ) {
			serializePoint((Point) value, target);
		}
		else if ( value instanceof LineString ) {
			serializeLineString((LineString) value, target);
		}
		else if ( value instanceof Polygon ) {
			serializePolygon((Polygon) value, target);
		}
		else {
			throw new IllegalArgumentException("Geometries of type " + value.getGeometryType() + " not supported.");
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Geometry deserialize(ByteBuffer src) throws BufferUnderflowException {
		byte type = src.get();
		boolean empty = (type & EMPTY) != 0;
		if ( (type & TYPE_POINT) != 0 ) {
			return empty ? factory.createPoint() : deserializePoint(src);
		}
		else if ( (type & TYPE_LINESTRING) != 0 ) {
			return empty ? factory.createLineString() : deserializeLineString(src);
		}
		else if ( (type & TYPE_POLYGON) != 0 ) {
			return empty ? factory.createPolygon() : deserializePolygon(src);
		}
		else {
			throw new IllegalArgumentException("Illegal Geometry type: " + (type) + ".");
		}
	}

	public int getSerializedSize(Geometry value) {
		if ( value instanceof Point ) {
			return value.isEmpty() ? Byte.BYTES : Byte.BYTES + 2 * Double.BYTES;
		}
		else if ( value instanceof LineString ) {
			return value.isEmpty() ? Byte.BYTES
					: Byte.BYTES + getCoordinateSequenceByteSize(((LineString) value).getCoordinateSequence());
		}
		else if ( value instanceof Polygon ) {
			if ( value.isEmpty() )
				return Byte.BYTES;
			Polygon p = (Polygon) value;
			int result = Byte.BYTES + Short.BYTES
					+ getCoordinateSequenceByteSize(p.getExteriorRing().getCoordinateSequence());
			for (int i = 0; i < p.getNumInteriorRing(); i++)
				result += getCoordinateSequenceByteSize(p.getInteriorRingN(i).getCoordinateSequence());
			return result;
		}
		else {
			throw new IllegalArgumentException("Geometries of type " + value.getGeometryType() + " not supported.");
		}
	}

	private static void serializePoint(Point point, ByteBuffer target) throws BufferOverflowException {
		if ( point.isEmpty() ) {
			target.put((byte) (TYPE_POINT | EMPTY));
			return;
		}

		final int byteSize = 2 * Double.BYTES + Byte.BYTES;

		if ( target.remaining() < byteSize )
			throw OVERFLOW;

		target.put(TYPE_POINT);
		target.putDouble(point.getCoordinate().x);
		target.putDouble(point.getCoordinate().y);
	}

	private static void serializeLineString(LineString linestring, ByteBuffer target) throws BufferOverflowException {
		if ( linestring.isEmpty() ) {
			target.put((byte) (TYPE_LINESTRING | EMPTY));
			return;
		}

		final CoordinateSequence seq = linestring.getCoordinateSequence();
		final int byteSize = getCoordinateSequenceByteSize(seq) + Byte.BYTES;

		if ( target.remaining() < byteSize )
			throw OVERFLOW;

		target.put(TYPE_LINESTRING);
		serializeCoordinateSequence(seq, target);
	}

	private static void serializePolygon(Polygon polygon, ByteBuffer target) throws BufferOverflowException {
		if ( polygon.isEmpty() ) {
			target.put((byte) (TYPE_POLYGON | EMPTY));
			return;
		}

		final int innerRings = polygon.getNumInteriorRing();

		if ( innerRings > Constants.USHORT_MAX_VALUE )
			throw new IllegalArgumentException("More than " + Constants.USHORT_MAX_VALUE + " inner rings in Polygon.");

		int byteSize = Byte.BYTES + Short.BYTES
				+ getCoordinateSequenceByteSize(polygon.getExteriorRing().getCoordinateSequence());
		for (int i = 0; i < innerRings; i++)
			byteSize += getCoordinateSequenceByteSize(polygon.getInteriorRingN(i).getCoordinateSequence());

		if ( target.remaining() < byteSize )
			throw OVERFLOW;

		target.put(TYPE_POLYGON);
		target.putShort((short) innerRings);
		serializeCoordinateSequence(polygon.getExteriorRing().getCoordinateSequence(), target);
		for (int i = 0; i < innerRings; i++)
			serializeCoordinateSequence(polygon.getInteriorRingN(i).getCoordinateSequence(), target);
	}

	private Point deserializePoint(ByteBuffer src) {
		return factory.createPoint(new Coordinate(src.getDouble(), src.getDouble()));
	}

	private LineString deserializeLineString(ByteBuffer src) {
		return factory.createLineString(deserializeCoordinateSequence(src));
	}

	private Polygon deserializePolygon(ByteBuffer src) {
		final int innerRings = Short.toUnsignedInt(src.getShort());
		LinearRing shell = factory.createLinearRing(deserializeCoordinateSequence(src));
		LinearRing[] holes = new LinearRing[innerRings];
		for (int i = 0; i < innerRings; i++) {
			holes[i] = factory.createLinearRing(deserializeCoordinateSequence(src));
		}
		return factory.createPolygon(shell, holes);
	}

	private static int getCoordinateSequenceByteSize(CoordinateSequence seq) {
		return (Double.BYTES * 2 * seq.size()) + Short.SIZE;
	}

	private static void serializeCoordinateSequence(CoordinateSequence seq, ByteBuffer target) {
		if ( seq.size() > Constants.USHORT_MAX_VALUE )
			throw new IllegalArgumentException(
					"More than " + Constants.USHORT_MAX_VALUE + " coordinates in Linestring.");
		target.putShort((short) seq.size());
		for (int i = 0; i < seq.size(); i++) {
			target.putDouble(seq.getX(i));
			target.putDouble(seq.getY(i));
		}
	}

	private static CoordinateSequence deserializeCoordinateSequence(ByteBuffer src) {
		final int numCoords = Short.toUnsignedInt(src.getShort());
		final CoordinateSequence cs = new CoordinateArraySequence(numCoords);
		for (int i = 0; i < numCoords; i++) {
			cs.getCoordinate(i).x = src.getDouble();
			cs.getCoordinate(i).y = src.getDouble();
		}
		return cs;
	}
}
