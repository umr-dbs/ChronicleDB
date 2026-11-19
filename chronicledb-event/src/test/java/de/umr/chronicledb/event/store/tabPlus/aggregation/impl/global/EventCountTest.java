package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

import java.nio.ByteBuffer;

import de.umr.chronicledb.event.store.event.SimpleSystemTimeEvent;
import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.event.impl.SimpleEvent;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import de.umr.event.schema.EventSchema;

/**
 * 
 */
public class EventCountTest {

	@SuppressWarnings({ "unchecked", "rawtypes" })
	@Test
	public void testExecNonNull() {
		EventSchema s = new EventSchema(new Attribute("A", DataType.BYTE));
		EventCount ec = new EventCount();

		var compiled = new EventAggregateCompiler(s).compile(ec);

		var check = compiled.getAggregateFunction().lift(new SimpleSystemTimeEvent(new Object[] { Byte.valueOf((byte) 1) }, 1L, 1L));

		Assert.assertNotNull(check);
		Assert.assertSame(Long.class, check.getClass());
		Assert.assertEquals(1L, ((Long) check).longValue());

		FixedSizeSerializer fss = compiled.getSerializer();

		ByteBuffer bb = ByteBuffer.allocate(fss.getSerializedSize());
		fss.serialize(check, bb);

		Object retrieved = fss.deserialize(bb.flip());

		Assert.assertEquals(check, retrieved);
	}

//	@Test
//	public void testExecNull() {
//		EventSchema s = new EventSchema(new Attribute("A", DataType.BYTE));
//		EventCount ec = new EventCount();
//
//		var compiled = new EventAggregateCompiler(s).compile(ec);
//
//		var check = compiled.getAggregateFunction().lift(null);
//
//		Assert.assertFalse(check.isPresent());
//	}

}
