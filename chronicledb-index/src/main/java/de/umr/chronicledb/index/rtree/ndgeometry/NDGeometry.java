package de.umr.chronicledb.index.rtree.ndgeometry;

import java.util.Arrays;
import java.util.LinkedList;

public abstract class NDGeometry {

    NDCoordinate[] coordinates;

    public NDGeometry() {
    }

    public NDGeometry(NDCoordinate c) {
        coordinates = new NDCoordinate[1];
        coordinates[0] = c;
    }

    public NDGeometry(NDCoordinate[] coordinates) {
        setCoordinates(coordinates);
    }

    public NDCoordinate[] getCoordinates() {
        return coordinates;
    }

    public void setCoordinates(NDCoordinate[] coordinates) {
        if (coordinates == null) throw new IllegalArgumentException("No coordinates entered");
        int dimension = coordinates[0].getDimension();
        for (NDCoordinate c : coordinates) {
            if (c.getDimension() != dimension)
                throw new IllegalArgumentException("dimension doesnt fit");
        }
        this.coordinates = coordinates;
    }

    public int getDimension() {
        return coordinates != null ? coordinates[0].getDimension() : -1;
    }

    boolean contains(NDCoordinate c) {
        return false;
    }

    public double getArea(){
        return 0;
    }

    protected LinkedList<Double[]> getExtremeValues(){
        Double[] minValues = new Double[getDimension()];
        Double[] maxValues = new Double[getDimension()];
        for(int i = 0; i < getDimension(); i++){
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for(int j = 0; j < coordinates.length; j++){
                min = Math.min(min, coordinates[j].getOrdinate(i));
                max = Math.max(max, coordinates[j].getOrdinate(i));
            }
            minValues[i] = min;
            maxValues[i] = max;
        }
        LinkedList<Double[]> extremeValues = new LinkedList<>();
        extremeValues.add(minValues);
        extremeValues.add(maxValues);
        return extremeValues;
    }

    @Override
    public String toString() {
        return "NDGeometry{" +
                "coordinates=" + Arrays.toString(coordinates) +
                '}';
    }
}
