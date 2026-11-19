package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;


/**
 * 
 */
public class FloatSerializerTest extends FixedSizeSerializerTest<Float> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Float> getSerializer() {
		return FloatSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Float getValue() {
		return 42f;
	}

}
