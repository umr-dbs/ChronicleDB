package de.umr.chronicledb.event.util;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import de.umr.event.schema.Attribute.DataType;

/**
 * 
 */
public final class TestUtil {

	private TestUtil() {
	}

	public static final Path TEST_ROOT_DIR =
		Paths.get(System.getProperty("user.home"), "chronicle-next-tests", "event");

	public static Object createValue(DataType dt) {
		return createValue(dt, 0);
	}

	public static Object createValue(DataType dt, int offset) {
		switch (dt) {
			case BOOLEAN:
				return Boolean.TRUE;
			case BYTE:
				return Byte.valueOf((byte) (1 + offset));
			case SHORT:
				return Short.valueOf((short) (2 + offset));
			case INTEGER:
				return Integer.valueOf(3 + offset);
			case LONG:
				return Long.valueOf(4 + offset);
			case FLOAT:
				return Float.valueOf(5.0f + offset);
			case DOUBLE:
				return Double.valueOf(6.0 + offset);
			case STRING:
				return String.valueOf((7 + offset));
			case GEOMETRY:
				return new GeometryFactory().createPoint(new Coordinate(8.0 + offset, 8.0 + offset));
			default:
				throw new IllegalArgumentException("Invalid type: " + dt);
		}
	}
}
