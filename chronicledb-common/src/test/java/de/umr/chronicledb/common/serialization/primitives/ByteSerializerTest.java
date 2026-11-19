package de.umr.chronicledb.common.serialization.primitives;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;



/**
 * 
 */
public class ByteSerializerTest extends FixedSizeSerializerTest<Byte> {

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected FixedSizeSerializer<Byte> getSerializer() {
		return ByteSerializer.INSTANCE;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	protected Byte getValue() {
		return (byte) 42;
	}

	

}
