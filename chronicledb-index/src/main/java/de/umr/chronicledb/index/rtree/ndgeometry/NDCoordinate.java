package de.umr.chronicledb.index.rtree.ndgeometry;

import java.util.Arrays;
import java.util.function.BiFunction;
import java.util.function.Function;

public class NDCoordinate implements Comparable<NDCoordinate> {

    private final double[] coordinate;

    /**
     * creates a 2D Coordinate
     */
    public NDCoordinate(){
        coordinate = new double[2];
    }

    /**
     * creates an n-dimensional Coordinate. Every value is set to 0
     * @param dimension the dimension
     */
    public NDCoordinate(int dimension) {
        coordinate = new double[dimension];
    }

    /**
     * Constructor for creating a NDCoordinate with given values
     *
     * @param values The per-ordinate values of the coordinate
     */
    public NDCoordinate(double[] values) {
        this.coordinate = new double[values.length];
        for(int i = 0; i < values.length; i++){
            setOrdinate(i, values[i]);
        }
    }

    /**
     * Varargs constructor for creating a ND Coordinate
     *
     * @param values variable many doubles
     */
    public NDCoordinate(Double... values) {
        this.coordinate = Arrays.stream(values).mapToDouble(x -> x).toArray();
    }

    /**
     * Get the dimension of the coordinate
     * @return The dimension of the coordinate
     */
    public int getDimension() {
        return coordinate.length;
    }

    /**
     * Retrieve all coordinates of the NDCoordinate
     * @return The coordinates
     */
    public double[] getCoordinate() {
        return coordinate;
    }

    /**
     * Get the value of one given ordinate of the coordinate
     * @param dimension The ordinate/dimension from which one wants the value
     * @return The value of the coordinate on the given dimension
     */
    public double getOrdinate(int dimension){
        return coordinate[dimension];
    }

    /**
     * Sets the value of one ordinate of the coordinate
     * @param dimension The ordinate/dimension on which the value should be set
     * @param value The value
     */
    public void setOrdinate(int dimension, double value) {
        coordinate[dimension] = value;
    }

    @Override
    public int compareTo(NDCoordinate other) {
        if (other.getClass() != this.getClass() || other.getDimension() != this.getDimension())
            throw new IllegalArgumentException("Coordinates cant be compared");
        for (int i = 0; i < coordinate.length; i++) {
            if (coordinate[i] < other.coordinate[i])
                return -1;
            if (coordinate[i] > other.coordinate[i])
                return 1;
        }
        return 0;
    }

    @Override
    public boolean equals(Object obj){
        if (obj.getClass() != this.getClass())
            return false;
        return compareTo((NDCoordinate) obj) == 0;
    }

    /**
     * Distance to other Coordinate with Euclidean metric
     * @param c the coordinate to measure the distance
     * @return the distance to c
     */
    public double distanceToND(NDCoordinate c) {
        return distanceToND(c, (x, y) -> {
            double sum = 0;
            for(int i = 0; i < x.getDimension(); i++){
                sum += Math.pow(x.getOrdinate(i) - y.getOrdinate(i), 2);
            }
            return Math.sqrt(sum);
        });
    }

    /**
     * Distance to other Coordinate with a given metric
     * @param c the coordinate to measure the distance
     * @param metric metric
     * @return the distance to c using metric
     */
    public double distanceToND(NDCoordinate c, BiFunction<NDCoordinate, NDCoordinate, Double> metric){
        return metric.apply(this, c);
    }

    /**
     * Calculates distance to zero with Euclidean metric
     * @return Distance to zero
     */
    public double distanceToZero(){
        return distanceToZero(x -> {
            double sum = 0;
            for(int i = 0; i < x.getDimension(); i++){
                sum += Math.pow(x.getOrdinate(i), 2);
            }
            return Math.sqrt(sum);
        });
    }

    public double distanceToZero(Function<NDCoordinate, Double> metric){
        return metric.apply(this);
    }

    /**
     * @return A deep copy of the coordinate
     */
    public NDCoordinate copy(){
        double[] values = new double[this.getDimension()];
        if (this.getDimension() >= 0) System.arraycopy(this.coordinate, 0, values, 0, this.getDimension());
        return new NDCoordinate(values);
    }

    @Override
    public String toString() {
        return "NDCoordinate{" +
                "coordinate=" + Arrays.toString(coordinate) +
                '}';
    }

    /**
     * Calculates a new NDCoordinate with added values
     * @param lengthOfEachDimension The values which should be added to the coordinate
     * @return new Coordinate
     */
    public NDCoordinate addValues(double[] lengthOfEachDimension){
        if(lengthOfEachDimension.length != this.getDimension()) {
            throw new IllegalArgumentException("dimension doesnt fit");
        }
        NDCoordinate addedVector = new NDCoordinate();
        for(int i = 0; i < this.getDimension(); i++){
            addedVector.setOrdinate(i, this.getOrdinate(i) + lengthOfEachDimension[i]);
        }
        return addedVector;
    }
}
