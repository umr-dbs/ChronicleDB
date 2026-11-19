package de.umr.chronicledb.common.serialization.primitives;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

import org.junit.Assert;
import org.junit.Test;


/**
 * 
 */
public class StringSerializerTest {

	@Test
	public void testAsciiOk( ) {
		testOK("abcde");
	}
	
	@Test
	public void testSpecialOk( ) {
		testOK("abcdäöü");
	}
	
	@Test
	public void testEmptyOk( ) {
		testOK("");
	}

	@Test
	public void testFourByteCharacterOk() {
		testOK("🙂");
	}

	@Test(expected = BufferOverflowException.class)
	public void testSerializeOverflowLen() {
		StringSerializer s = StringSerializer.INSTANCE;
		ByteBuffer target = ByteBuffer.allocate(Short.BYTES-1);
		s.serialize("A", target);
	}
	
	@Test(expected = BufferOverflowException.class)
	public void testSerializeOverflow() {
		StringSerializer s = StringSerializer.INSTANCE;
		ByteBuffer target = ByteBuffer.allocate(Short.BYTES);
		s.serialize("A", target);
	}
	
	@Test(expected = BufferOverflowException.class)
	public void testSerializeOverflowSpecial() {
		StringSerializer s = StringSerializer.INSTANCE;
		ByteBuffer target = ByteBuffer.allocate(Short.BYTES+1);
		s.serialize("Ä", target);
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testDeserializerUnderflowLen() {
		StringSerializer s = StringSerializer.INSTANCE;
		ByteBuffer target = ByteBuffer.allocate(Short.BYTES-1);
		s.deserialize(target);
	}
	
	@Test(expected = BufferUnderflowException.class)
	public void testDeserializerUnderflowData() {
		StringSerializer s = StringSerializer.INSTANCE;
		ByteBuffer target = ByteBuffer.allocate(Short.BYTES);
		target.putShort(0,(short)10);
		s.deserialize(target);
	}
	
	
	private void testOK(String value) {
		StringSerializer s = StringSerializer.INSTANCE;

		ByteBuffer target = ByteBuffer.allocate(value.length()*4+Short.BYTES);
		
		s.serialize(value, target);
		
		target.flip();
		
		Assert.assertEquals(value, s.deserialize(target));
		
	}
	
	
}
