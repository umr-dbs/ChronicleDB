package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;


/**
 * 
 */
public class DoubleSerializerTest extends FixedSizeSerializerTest<Double> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Double> getSerializer() {
		return DoubleSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Double getValue() {
		return 42d;
	}

}
