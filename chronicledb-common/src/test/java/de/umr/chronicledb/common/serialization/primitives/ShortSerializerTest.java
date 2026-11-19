package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;


/**
 * 
 */
public class ShortSerializerTest extends FixedSizeSerializerTest<Short> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Short> getSerializer() {
		return ShortSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Short getValue() {
		return (short) 42;
	}

}
