package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;



/**
 * 
 */
public class BooleanSerializerTest extends FixedSizeSerializerTest<Boolean> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Boolean> getSerializer() {
		return BooleanSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Boolean getValue() {
		return Boolean.TRUE;
	}

	

}
