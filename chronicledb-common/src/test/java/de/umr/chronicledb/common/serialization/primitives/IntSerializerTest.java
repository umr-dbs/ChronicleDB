package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;


/**
 * 
 */
public class IntSerializerTest extends FixedSizeSerializerTest<Integer> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Integer> getSerializer() {
		return IntSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Integer getValue() {
		return 42;
	}

}
