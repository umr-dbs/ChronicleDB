package de.umr.chronicledb.common.query.aggregation;

import java.util.Optional;

/**
 * General interface for an aggregate function. Most aggregates can be split
 * into three simple methods:
 * <ol>
 * <li>lift: Compute an intermediate value from a the given input value.</li>
 * <li>merge: Merge two intermediate values.</li>
 * <li>lower: Turn an intermediate value into the actual aggregation value.
 * </ol>
 * <p>
 * As an example consider the average function applied to real-valued numbers.
 * We compose the average of two values the sum and the number of values the sum
 * is composed of. Hence for a given number x, lift would return a pair (x,1) as
 * intermediate values.
 * <p>
 * The merge of two intermediate values (x1,n1), (x2,n2) is simply (x1+x2,
 * n1+n2).
 * <p>
 * Finally, to obtain the average value from an intermediate value (x,n) we need
 * to return x/n.
 * 
 * @param <IN>
 *            The input type.
 * @param <MERGE>
 *            The intermediate result type.
 * @param <OUT>
 *            The final result type.
 */
public interface Aggregate<IN, MERGE, OUT> {

	/** The id of this aggregate function must be unique within the given context (e.g., an index)*/
	String getId();

	/**
	 * Computes an intermediate value from the given input value.
	 * 
	 * @param in
	 *            The input value.
	 * @return The computed intermediate value if possible,
	 *         {@link Optional#empty()} otherwise (e.g., Due to null values).
	 */
	MERGE lift(IN in);

	/**
	 * Merges two intermediate values.
	 * 
	 * @param left
	 *            The first intermediate value
	 * @param right
	 *            The second intermediate value
	 * @return The merged intermediate value
	 */
	MERGE merge(MERGE left, MERGE right);

	/**
	 * Computes the final from the given intermediate value.
	 * 
	 * @param in
	 *            The value to apply lower to.
	 * @return The final aggregate value for the given input.
	 */
	OUT lower(MERGE in);
}
