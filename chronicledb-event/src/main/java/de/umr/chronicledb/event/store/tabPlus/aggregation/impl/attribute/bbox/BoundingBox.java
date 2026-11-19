package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeBoundingBox;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.locationtech.jts.geom.*;

/**
 * This class models a 2D axis-parallel bounding box of geometries. It
 * represents the merge type for {@link AttributeBoundingBox} aggregates. 
 */
@Data
@AllArgsConstructor
public final class BoundingBox {

	/** The x-coordinate of the lower left corner of the bounding box */
	private final double minX;
	/** The y-coordinate of the lower left corner of the bounding box */
	private final double minY;
	/** The x-coordinate of the upper right corner of the bounding box */
	private final double maxX;
	/** The y-coordinate of the upper right corner of the bounding box */
	private final double maxY;
	
	/** 
	 * A bounding box instance for empty geometries. Refer to {@link Geometry#isEmpty()} 
	 * for further details.
	 */
	public static final BoundingBox EMPTY_BOUNDING_BOX = new BoundingBox(
			Double.NaN,Double.NaN,Double.NaN,Double.NaN
	);
	
	/**
	 * @param other The bounding box to check for intersection
	 * @return <code>true</code> if this bounding box intersects the given one, <code>false</otherwise>
	 */
	public boolean intersects(BoundingBox other) {
		return  !(Double.isNaN(minX) || Double.isNaN(other.minX)) && 
				!( minX > other.maxX 
				|| maxX < other.minX
				|| minY > other.maxY 
				|| maxY < other.minY );
	}

	/**
	 * @param other The bounding box to check for containment
	 * @return <code>true</code> if this bounding box contains the given one, <code>false</otherwise>
	 */
	public boolean contains(BoundingBox other) {
		return  !(Double.isNaN(minX) || Double.isNaN(other.minX))
				&& minX <= other.minX
				&& minY <= other.minY
				&& maxX >= other.maxX
				&& maxY >= other.maxY;
	}

	/**
	 * @return A geometry representing this bounding box.
	 */
	public Geometry toGeometry() {
		GeometryFactory gf = new GeometryFactory();
		if ( minX == maxX && minY == maxY)
			return gf.createPoint( new Coordinate(minX,minY));
		else if ( minX == maxX || minY == maxY )
			return gf.createLineString(new Coordinate[]{
				new Coordinate(minX,minY),
				new Coordinate(maxX,maxY)
			});
		else {
			return gf.createPolygon(gf.createLinearRing(new Coordinate[] {
				new Coordinate(minX, minY),
				new Coordinate(maxX, minY),
				new Coordinate(maxX, maxY),
				new Coordinate(minX, maxY),
				new Coordinate(minX, minY)
			}));
		}
	}

	/**
	 * Creates a bounding box from a {@link Geometry}
	 * @param in The geometry
	 * @return The corresponding bounding box
	 */
	public static BoundingBox fromGeometry(Geometry in) {
		if ( in.isEmpty() ) {
			return EMPTY_BOUNDING_BOX;
		}
		else if ( in instanceof Point) {
			Point p = (Point) in;
			return new BoundingBox(p.getCoordinate().x, p.getCoordinate().y,p.getCoordinate().x, p.getCoordinate().y);
		}
		else {
			Geometry env = in.getEnvelope();
			if ( env instanceof LineString) {
				LineString ls = (LineString) env;

				double minx = Math.min(ls.getCoordinateN(0).x, ls.getCoordinateN(1).x);
				double miny = Math.min(ls.getCoordinateN(0).y, ls.getCoordinateN(1).y);
				double maxx = Math.max(ls.getCoordinateN(0).x, ls.getCoordinateN(1).x);
				double maxy = Math.max(ls.getCoordinateN(0).y, ls.getCoordinateN(1).y);

				return new BoundingBox(minx, miny,maxx, maxy);

			}
			else {
				Polygon p = (Polygon) env;
				return new BoundingBox(
						p.getExteriorRing().getCoordinateN(0).x, p.getExteriorRing().getCoordinateN(0).y,
						p.getExteriorRing().getCoordinateN(2).x, p.getExteriorRing().getCoordinateN(2).y);
			}
		}
	}
}
