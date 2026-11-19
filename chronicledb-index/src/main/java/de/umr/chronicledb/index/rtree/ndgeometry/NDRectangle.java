package de.umr.chronicledb.index.rtree.ndgeometry;

import java.util.LinkedList;

public class NDRectangle extends NDGeometry implements Comparable<NDRectangle> {

    /**
     * Defines rectangle using two coordinates
     * @param c1 The first coordinate
     * @param c2 The second coordinate
     */
    public NDRectangle(NDCoordinate c1, NDCoordinate c2) {
        super(new NDCoordinate[]{c1, c2});
    }

    /**
     * Defines a rectangle by its most negative point and the length of each side
     * @param c The most negative point of the rectangle
     * @param lengthEachDimension The length of each side of the rectangle by dimension
     */
    public NDRectangle(NDCoordinate c, double[] lengthEachDimension) {
        super(new NDCoordinate[]{c, c.addValues(lengthEachDimension)});
    }

    /**
     * Defines a rectangle using coordinates
     * @param coordinates The coordinates
     */
    public NDRectangle(NDCoordinate[] coordinates){
        super(coordinates);
    }

    /**
     * Defines a rectangle by one point (ie a rectangle without area)
     * @param coordinate The coordinate
     */
    public NDRectangle(NDCoordinate coordinate){
        super(new NDCoordinate[]{coordinate, coordinate.copy()});
    }

    /**
     * Creates a rectangle from a given geometry if geometry has more than 1 coordinate, rectangle will have the maximum values of each dimension
     * @param geometry The geometry by which to create the rectangle
     */
    public NDRectangle(NDGeometry geometry){
        if(geometry.getCoordinates().length == 0){
            this.coordinates = new NDCoordinate[2];
            this.coordinates[0] = new NDCoordinate(geometry.getDimension());
            this.coordinates[1] = new NDCoordinate((geometry.getDimension()));
        }

        if(geometry.getCoordinates().length == 1){
            this.coordinates = new NDCoordinate[2];
            this.coordinates[0] = geometry.getCoordinates()[0].copy();
            this.coordinates[1] = geometry.getCoordinates()[0].copy();
        }

        if(geometry.getCoordinates().length >= 2){
            this.coordinates = new NDCoordinate[2];
            this.coordinates[0] = geometry.getCoordinates()[0].copy();
            this.coordinates[1] = geometry.getCoordinates()[1].copy();
            this.reshapeRectangle(geometry);
        }
    }

    @Override
    public double getArea() {
        double area = 1;
        for (int i = 0; i < this.getDimension(); i++) {
            area *= Math.abs(this.coordinates[0].getOrdinate(i) - this.coordinates[1].getOrdinate(i));
        }
        return getDimension() == 0 ? 0 : area;
    }



    /**
     * Checks whether the rectangle overlaps with the given rectangle
     * @param rectangle The rectangle with which one might overlap with
     * @return <code>true</code> if the two rectangles overlap
     */
    public boolean overlaps(NDRectangle rectangle) {
        for (int i = 0; i < getDimension(); i++) {
            double thisUpper = getUpperSide(i);
            double thisLower = getLowerSide(i);
            double otherUpper = rectangle.getUpperSide(i);
            double otherLower = rectangle.getLowerSide(i);
            if (thisUpper < otherLower || otherUpper < thisLower) {
                return false;
            }
        }
        return true;
    }


    public boolean isPoint(){
        return this.coordinates[0].equals(this.coordinates[1]);
    }

    /**
     * checks if rectangle contains a coordinate
     * @param c the coordinate to check
     * @return <code>true</code> if rectangle contains coordinate
     */
    public boolean contains(NDCoordinate c) {
        if (c.getDimension() != this.getDimension()) throw new IllegalArgumentException("c has different dimension");
        for (int i = 0; i < this.getDimension(); i++) {
            if (c.getOrdinate(i) < Math.min(this.coordinates[0].getOrdinate(i), this.coordinates[1].getOrdinate(i)) ||
                    c.getOrdinate(i) > Math.max(this.coordinates[0].getOrdinate(i), this.coordinates[1].getOrdinate(i)))
                return false;
        }
        return true;
    }

    /**
     * Checks if the rectangle contains the geometry
     * @param geometry The geometry
     * @return <code>true</code> if rectangle contains coordinate
     */
    public boolean contains(NDGeometry geometry){
        NDCoordinate[] coordinates = geometry.getCoordinates();
        for (NDCoordinate coordinate : coordinates) {
            if (!contains(coordinate))
                return false;
        }
        return true;
    }

    /**
     * @param ordinate the given ordinate/dimension/axis
     * @return the margin perpendicular to the given ordinate
     */
    private double getMarginByOrdinate(int ordinate) {
        double result = 1;
        for (int j = 0; j < getDimension(); j++) {
            if (j != ordinate) {
                result *= coordinates[0].getOrdinate(j) - coordinates[1].getOrdinate(j);
            }
        }
        return Math.abs(result);
    }

    /**
     * Calculates the margin of the rectangle
     * @return the margin (the sum of the length of all sides)
     */
    public double getMargin() {
        double result = 0;
        for (int i = 0; i < getDimension(); i++) {
            result += 2 * getMarginByOrdinate(i);
        }
        return result;
    }

    /**
     * @param dimension the axis on which to determine the value
     * @return the lower side of the rectangle in the given dimension
     */
    public double getLowerSide(int dimension) {
        return Math.min(coordinates[0].getOrdinate(dimension), coordinates[1].getOrdinate(dimension));
    }

    /**
     * @param dimension the axis on which to determine the value
     * @return the upper side of the rectangle in the given dimension
     */
    public double getUpperSide(int dimension) {
        return Math.max(coordinates[0].getOrdinate(dimension), coordinates[1].getOrdinate(dimension));
    }

    /**
     * returns dimension of rectangle
     * @return dimension of rectangle
     */
    public int getDimension() {
        return this.coordinates != null ? this.coordinates[0].getDimension() : -1;
    }


    /**
     * reshapes the rectangle with given values. if values are bigger/smaller rectangle gets reshaped
     * @param geometry The geometry by which to reshape
     */
    public void reshapeRectangle(NDGeometry geometry){
        if(geometry.getDimension() != this.getDimension()) throw new IllegalArgumentException("Dimension differ");
        LinkedList<Double[]> minMax = geometry.getExtremeValues();
        for(int i = 0; i < getDimension(); i++){
            double max = minMax.getLast()[i];
            double min = minMax.getFirst()[i];
            double value1 = this.coordinates[0].getOrdinate(i);
            double value2 = this.coordinates[1].getOrdinate(i);

            if(value1 < value2) {
                this.coordinates[0].setOrdinate(i, Math.min(min, value1));
                this.coordinates[1].setOrdinate(i, Math.max(max, value2));
            }
            else {
                this.coordinates[0].setOrdinate(i, Math.max(max, value1));
                this.coordinates[1].setOrdinate(i, Math.min(min, value2));
            }
        }
    }

    /**
     * Copies the rectangle
     * @return An exact copy of the rectangle
     */
    public NDRectangle copy(){
        return new NDRectangle(new NDCoordinate[]{this.coordinates[0].copy(), this.coordinates[1].copy()});
    }

    /**
     * Calculates the expansion of the area if one would reshape the rectangle with the given geometry
     * @param geometry The given geometry which is theoretically used to reshape
     * @return The potential expansion of the area
     */
    public double getPotentialAreaExpand(NDGeometry geometry){
        NDRectangle rectangle = new NDRectangle(new NDCoordinate[]{this.coordinates[0].copy(), this.coordinates[1].copy()});
        rectangle.reshapeRectangle(geometry);
        return rectangle.getArea() - this.getArea();
    }

    /**
     * Calculates the expansion of the area if one would reshape the rectangle with the given rectangle
     * @param other The given rectangle which is theoretically used to reshape
     * @return The potential expansion of the perimeter
     */
    public double getPotentialPerimExpand(NDRectangle other) {
        NDRectangle temp = this.copy();
        temp.reshapeRectangle(other);
        return temp.getPerim() - this.getPerim();
    }

    /**
     * Computes the separation between two rectangles on the given axis
     * @param other the other rectangle in question
     * @param axis the axis on which to determine the separation
     * @return the separation between this and the given rectangle on the given axis
     */
    public double getSeparation(NDRectangle other, int axis) {
        double lowerSide1 = getLowerSide(axis);
        double upperSide1 = getUpperSide(axis);
        double lowerSide2 = other.getLowerSide(axis);
        double upperSide2 = other.getUpperSide(axis);

        if (upperSide1 < lowerSide2) {
            return lowerSide2 - upperSide1;
        } else if (upperSide2 < lowerSide1) {
            return lowerSide1 - upperSide2;
        } else {
            // if the above two cases aren't true then there is no separation (the entries overlap on the given axis)
            return 0;
        }
    }

    /**
     * Calculates the overlap between the current rectangle and the given geometry without any changes in their geometry
     * @param other a rectangle of the same dimension
     * @return the overlap between the rectangle and the given geometry
     */
    public double getOverlap(NDRectangle other) {
        double result = 1;
        for (int i = 0; i < getDimension(); i++) {
            double delta = Math.min(this.getUpperSide(i), other.getUpperSide(i)) - Math.max(this.getLowerSide(i), other.getLowerSide(i));
            if (delta <= 0) {
                return 0;
            } else {
                result *= delta;
            }
        }
        return result;
    }

    /**
     * Computes the intersecting rectangle of this rectangle and the given one.
     * @param other The rectangle with which to calculate the intersection
     * @return The intersecting rectangle if the two rectangles overlap, otherwise null
     */
    public NDRectangle intersect(NDRectangle other) {
        if (!overlaps(other)) {
            return null;
        }
        int dim = getDimension();
        double[] upper = new double[dim];
        double[] lower = new double[dim];
        for (int i = 0; i < dim; i++) {
            double thisUpper = getUpperSide(i);
            double thisLower = getLowerSide(i);
            double otherUpper = other.getUpperSide(i);
            double otherLower = other.getLowerSide(i);
            upper[i] = Math.min(thisUpper, otherUpper);
            lower[i] = Math.max(thisLower, otherLower);
        }
        return new NDRectangle(new NDCoordinate[]{new NDCoordinate(lower), new NDCoordinate(upper)});
    }

    /**
     * Computes the perimeter of the rectangle as defined in the context of the Revised R*-Tree
     * @return The perimeter of this rectangle
     */
    public double getPerim() {
        double result = 0;
        for (int i = 0; i < getDimension(); i++) {
            result += getUpperSide(i) - getLowerSide(i);
        }
        return result;
    }

    /**
     * Computes the middle point of the rectangle
     * @return The point in the middle of this rectangle
     */
    public NDCoordinate getMiddlePoint() {
        int dim = getDimension();
        double[] acc = new double[dim];
        for (int i = 0; i < dim; i++) {
            double upper = getUpperSide(i);
            double lower = getLowerSide(i);
            acc[i] = (upper - lower) / 2;
        }
        return new NDCoordinate(acc);
    }

    /**
     * creates a NDCoordinate that is the center of the rectangle
     * @return a coordinate which is the center of the rectangle
     */
    public NDCoordinate getCenterCoordinate(){
        double[] center = new double[getDimension()];
        for(int d = 0; d < getDimension(); d++){
            center[d] = (this.coordinates[0].getOrdinate(d) + this.coordinates[1].getOrdinate(d))/2;
        }
        return new NDCoordinate(center);
    }

    @Override
    public int compareTo(NDRectangle o) {
        if(getDimension() != o.getDimension())
            throw new IllegalArgumentException("dimension different");

        NDCoordinate[] rec = this.getCoordinates();
        NDCoordinate[] oRec = o.getCoordinates();

        for (int i = 0; i < getDimension(); i++) {
            double minRec = Math.min(rec[0].getOrdinate(i),rec[1].getOrdinate(i));
            double minOrec = Math.min(oRec[0].getOrdinate(i),oRec[1].getOrdinate(i));
            if (minRec < minOrec)
                return -1;
            if(minRec > minOrec)
                return 1;
            double maxRec = Math.max(rec[0].getOrdinate(i), rec[1].getOrdinate(i));
            double maxOrec = Math.max(oRec[0].getOrdinate(i),oRec[1].getOrdinate(i));
            if(maxRec < maxOrec)
                return -1;
            if(maxRec > maxOrec)
                return 1;
        }
        return 0;
    }

    @Override
    public boolean equals(Object obj) {
        if (this.getClass() != obj.getClass()) {
            return false;
        }
        if (this.getDimension() != ((NDRectangle) obj).getDimension()) {
            return false;
        }
        return compareTo((NDRectangle) obj) == 0;
    }

    @Override
    public String toString() {
        return super.toString();
    }
}
