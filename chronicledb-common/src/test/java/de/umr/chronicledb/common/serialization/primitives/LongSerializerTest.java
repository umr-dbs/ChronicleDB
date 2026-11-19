package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;


/**
 * 
 */
public class LongSerializerTest extends FixedSizeSerializerTest<Long> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Long> getSerializer() {
		return LongSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Long getValue() {
		return 42L;
	}

}
