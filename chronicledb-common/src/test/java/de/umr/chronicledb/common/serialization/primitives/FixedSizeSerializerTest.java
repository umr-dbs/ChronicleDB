package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;



/**
 * 
 */
public abstract class FixedSizeSerializerTest<T> {

	protected abstract FixedSizeSerializer<T> getSerializer();
	protected abstract T getValue();
	
	@Test
	public void testOK() {
		FixedSizeSerializer<T> s = getSerializer();
		ByteBuffer target = ByteBuffer.allocate(s.getSerializedSize());
		
		s.serialize(getValue(), target);

		target.flip();
		
		T check = s.deserialize(target);
		
		Assert.assertEquals(getValue(), check);
	}
	
	@Test( expected = BufferOverflowException.class )
	public void testSerializationInsufficientSpace() {
		FixedSizeSerializer<T> s = getSerializer();
		ByteBuffer target = ByteBuffer.allocate(s.getSerializedSize()-1);
		s.serialize(getValue(), target);
	}
	
	@Test( expected = BufferUnderflowException.class )
	public void testDeserializationInsufficientSpace() {
		FixedSizeSerializer<T> s = getSerializer();
		ByteBuffer src = ByteBuffer.allocate(s.getSerializedSize()-1);
		s.deserialize(src);
	}

}
