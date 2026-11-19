package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregateCompiler;
import de.umr.chronicledb.event.util.TestUtil;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.event.Event;
import de.umr.event.impl.SimpleEvent;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import de.umr.event.schema.EventSchema;

/**
 * 
 */
@RunWith(Parameterized.class)
public abstract class AttributeAggregateTest {

	@Parameters(name = "DataType={0}")
	public static Collection<Object[]> data() {
		List<Object[]> params = new ArrayList<>();
		for (DataType dt : DataType.values()) {
			params.add(new Object[] { dt });
		}
		return params;
	}

	protected final DataType type;

	/**
	 * Creates a new AttributeAggregateTest instance
	 */
	protected AttributeAggregateTest(DataType dt) {
		this.type = dt;
	}

	protected abstract AttributeAggregate getAggregateInstance(String attribute);

	protected abstract boolean supportsType(DataType type);

	protected abstract Object expectedLiftResult(DataType dt, Object v);

	protected abstract Object expectedMergeResult(DataType dt, Object v1, Object v2);

	protected abstract Object expectedLowerResult(DataType dt, Object v);

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Test
	public void testNonNull() {
		Attribute attrib = new Attribute("A", type);
		EventSchema schema = new EventSchema(attrib);

		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);
		EventAggregate ea = getAggregateInstance(attrib.getName());

		if ( !supportsType(type) ) {
			try {
				compiler.compile(ea);
				Assert.fail("Aggregate " + ea.getAggregateId() + " claims not to support data type " + type +
					" but compiled it.");
			}
			catch (IllegalArgumentException iae) {
				// Expected behavior
			}
		}
		else {
			PersistentAggregate<SystemTimeEvent, ?, ?> compiled = compiler.compile(ea);
			Event e1 = new SimpleEvent(new Object[] { TestUtil.createValue(type, 0) }, 0L);
			Event e2 = new SimpleEvent(new Object[] { TestUtil.createValue(type, 1) }, 1L);

			Aggregate agg = compiled.getAggregateFunction();
			var lifted1 = agg.lift(e1);
			var lifted2 = agg.lift(e2);

			Assert.assertNotNull(lifted1);
			Assert.assertEquals(expectedLiftResult(type, e1.get(0)), lifted1);

			Assert.assertNotNull(lifted2);
			Assert.assertEquals(expectedLiftResult(type, e2.get(0)), lifted2);

			// Test merge
			var merged = agg.merge(lifted1, lifted2);

			Assert.assertNotNull(merged);
			Assert.assertEquals(expectedMergeResult(type, lifted1, lifted2), merged);

			// Test lower
			var l = agg.lower(merged);
			Assert.assertNotNull(l);
			Assert.assertEquals(expectedLowerResult(type, merged), l);

			// Test serialization
			FixedSizeSerializer fss = compiled.getSerializer();
			ByteBuffer target = ByteBuffer.allocate(fss.getSerializedSize());
			fss.serialize(merged, target);

			Object restored = fss.deserialize(target.flip());

			Assert.assertEquals(merged, restored);

		}
	}

//	@SuppressWarnings({ "rawtypes", "unchecked" })
//	@Test
//	public void testNullable() {
//		Attribute attrib = new Attribute("A", type);
//		attrib.setNullable(true);
//		EventSchema schema = new EventSchema(attrib);
//
//		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);
//		EventAggregate ea = getAggregateInstance(attrib.getName());
//
//		if ( !supportsType(type) ) {
//			try {
//				compiler.compile(ea);
//				Assert.fail("Aggregate " + ea.getAggregateId() + " claims not to support data type " + type +
//					" but compiled it.");
//			}
//			catch (IllegalArgumentException iae) {
//				// Expected behavior
//			}
//		}
//		else {
//			PersistentAggregate<Event, ?, ?> compiled = compiler.compile(ea);
//			Event e1 = new SimpleEvent(new Object[] { TestUtil.createValue(type, 0) }, 0L);
//			Event e2 = new SimpleEvent(new Object[] { null }, 1L);
//
//			Aggregate agg = compiled.getAggregateFunction();
//			var lifted1 = agg.lift(e1);
//			var lifted2 = agg.lift(e2);
//
//			Assert.assertTrue(lifted1.isPresent());
//			Assert.assertEquals(expectedLiftResult(type, e1.get(0)), lifted1.get());
//
//			Assert.assertFalse(lifted2.isPresent());
//
//			// Test merge
//			var merged = agg.maybeMerge(lifted1, lifted2);
//
//			Assert.assertTrue(merged.isPresent());
//			Assert.assertEquals(lifted1.get(), merged.get());
//
//			// Test lower
//			var lowered = agg.maybeLower(merged);
//			Assert.assertTrue(lowered.isPresent());
//			Assert.assertEquals(expectedLowerResult(type, lifted1.get()), lowered.get());
//
//			lowered = agg.maybeLower(lifted2);
//			Assert.assertFalse(lowered.isPresent());
//
//			// Test serialization
//			FixedSizeSerializer fss = compiled.getSerializer();
//			ByteBuffer target = ByteBuffer.allocate(fss.getSerializedSize());
//			fss.serialize(merged.get(), target);
//
//			Object restored = fss.deserialize(target.flip());
//
//			Assert.assertEquals(merged.get(), restored);
//
//		}
//	}

}
