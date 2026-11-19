package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.bbox;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;


/**
 * Serializer for {@link BoundingBox}.
 */
public class BoundingBoxSerializer implements FixedSizeSerializer<BoundingBox> {
	
	/** The singleton instance */
	public static final BoundingBoxSerializer INSTANCE = new BoundingBoxSerializer();

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void serialize(BoundingBox value, ByteBuffer target) throws BufferOverflowException {
		target.putDouble(value.getMinX());
		target.putDouble(value.getMinY());
		target.putDouble(value.getMaxX());
		target.putDouble(value.getMaxY());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public BoundingBox deserialize(ByteBuffer src) throws BufferUnderflowException {
		return new BoundingBox(
				src.getDouble(), src.getDouble(),
				src.getDouble(), src.getDouble()
		);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int getSerializedSize() {
		return 4*Double.BYTES;
	}

}
