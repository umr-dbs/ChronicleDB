package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import org.junit.Assert;
import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;

/**
 * 
 */
public class GeometrySerializerTest {

	private final GeometryFactory gf = new GeometryFactory();

	@Test
	public void testSerializeEmptyPointOK() {
		testOK(gf.createPoint());
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializeEmptyPointOverflow() {
		testOverflow(gf.createPoint());
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializeEmptyPointUnderflow() {
		testUnderflow(gf.createPoint());
	}

	@Test
	public void testSerializePointOK() {
		testOK(gf.createPoint(new Coordinate(42.0, 1337.0)));
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializePointOverflow() {
		testOverflow(gf.createPoint(new Coordinate(42.0, 1337.0)));
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializePointUnderflow() {
		testUnderflow(gf.createPoint(new Coordinate(42.0, 1337.0)));
	}

	@Test
	public void testSerializeEmptyLineStringOK() {
		testOK(gf.createLineString());
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializeEmptyLineStringOverflow() {
		testOverflow(gf.createPoint());
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializeEmptyLineStringUnderflow() {
		testUnderflow(gf.createPoint());
	}

	@Test
	public void testSerializeLineStringOK() {
		testOK(gf.createLineString(new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 42.0),
				new Coordinate(42.0, 42.0), new Coordinate(1337.0, 1337.0) }));
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializeLineStringOverflow() {
		testOverflow(gf.createLineString(new Coordinate[] { new Coordinate(42.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(1337.0, 1337.0) }));
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializeLineStringUnderflow() {
		testUnderflow(gf.createLineString(new Coordinate[] { new Coordinate(42.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(1337.0, 1337.0) }));
	}

	@Test
	public void testSerializeEmptyPolygonOK() {
		testOK(gf.createPolygon());
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializeEmptyPolygonOverflow() {
		testOverflow(gf.createPolygon());
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializeEmptyPolygonUnderflow() {
		testUnderflow(gf.createPolygon());
	}

	@Test
	public void testSerializePolygonExteriorOK() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };

		testOK(gf.createPolygon(shell));
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializePolygonExteriorOverflow() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };

		testOverflow(gf.createPolygon(shell));
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializePolygonExteriorUnderflow() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };

		testUnderflow(gf.createPolygon(shell));
	}
	
	@Test
	public void testSerializePolygonOK() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };

		Coordinate[] hole = new Coordinate[] { new Coordinate(250.0, 0), new Coordinate(750.0, 0),
				new Coordinate(500.0, 250.0), new Coordinate(250.0, 0) };
		

		testOK(gf.createPolygon(gf.createLinearRing(shell), new LinearRing[] {gf.createLinearRing(hole)}));
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializePolygonOverflow() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };
		
		Coordinate[] hole = new Coordinate[] { new Coordinate(250.0, 0), new Coordinate(750.0, 0),
				new Coordinate(500.0, 250.0), new Coordinate(250.0, 0) };
		

		testOverflow(gf.createPolygon(gf.createLinearRing(shell), new LinearRing[] {gf.createLinearRing(hole)}));
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testSerializePolygonUnderflow() {
		Coordinate[] shell = new Coordinate[] { new Coordinate(42.0, 1337.0), new Coordinate(1337.0, 1337.0),
				new Coordinate(1337.0, 42.0), new Coordinate(42.0, 42.0), new Coordinate(42.0, 1337.0) };
		
		Coordinate[] hole = new Coordinate[] { new Coordinate(250.0, 0), new Coordinate(750.0, 0),
				new Coordinate(500.0, 250.0), new Coordinate(250.0, 0) };
		

		testUnderflow(gf.createPolygon(gf.createLinearRing(shell), new LinearRing[] {gf.createLinearRing(hole)}));
	}

	private void testOK(Geometry g) {
		GeometrySerializer gs = GeometrySerializer.INSTANCE;

		final int size = gs.getSerializedSize(g);

		ByteBuffer target = ByteBuffer.allocate(size);

		gs.serialize(g, target);

		target.flip();

		Geometry deserialized = gs.deserialize(target);

		Assert.assertEquals(g, deserialized);
	}
	
	private void testUnderflow(Geometry g) {
		GeometrySerializer gs = GeometrySerializer.INSTANCE;

		final int size = gs.getSerializedSize(g);

		ByteBuffer target = ByteBuffer.allocate(size);

		gs.serialize(g, target);

		target.flip();
		target.limit(target.limit()-1);
		gs.deserialize(target);
	}

	private void testOverflow(Geometry g) {
		GeometrySerializer gs = GeometrySerializer.INSTANCE;
		final int size = gs.getSerializedSize(g);
		ByteBuffer target = ByteBuffer.allocate(size - 1);
		gs.serialize(g, target);
	}

}
