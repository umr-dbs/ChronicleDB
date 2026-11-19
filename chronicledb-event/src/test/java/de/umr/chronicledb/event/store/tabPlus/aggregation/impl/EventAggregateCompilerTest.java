package de.umr.chronicledb.event.store.tabPlus.aggregation.impl;

import org.junit.Assert;
import org.junit.Test;

import de.umr.chronicledb.common.serialization.primitives.ByteSerializer;
import de.umr.chronicledb.common.serialization.primitives.LongSerializer;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.EventCount;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.GlobalAggregate;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import de.umr.event.schema.EventSchema;
import de.umr.event.schema.SchemaException;

/**
 * 
 */
public class EventAggregateCompilerTest {

	private static final EventSchema schema = new EventSchema(new Attribute("A", DataType.BYTE));

	@Test(expected = IllegalArgumentException.class)
	public void testUnsupportedAggregate() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		EventAggregate agg = new EventAggregate("FAIL") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};
		compiler.compile(agg);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testAttributeAggregateWOProvider() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		EventAggregate agg = new AttributeAggregate("A", "FAIL") {
		};
		compiler.compile(agg);
	}

	@Test(expected = IllegalArgumentException.class)
	public void testGlobalAggregateWOProvider() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		EventAggregate agg = new GlobalAggregate("FAIL") {
		};
		compiler.compile(agg);
	}

	@Test(expected = SchemaException.class)
	public void testAttributeAggregateCompileNotPresent() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		EventAggregate agg = new AttributeMin("B");
		compiler.compile(agg);
	}

	@Test
	public void testAttributeAggregateCompileSuccess() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		EventAggregate agg = new AttributeMin("A");
		var res = compiler.compile(agg);
		Assert.assertSame(ByteSerializer.class, res.getSerializer().getClass());
	}

	@Test
	public void testGlobalAggregateCompileSuccess() {
		EventAggregateCompiler compiler = new EventAggregateCompiler(schema);

		GlobalAggregate agg = new EventCount();
		var res = compiler.compile(agg);
		Assert.assertSame(LongSerializer.class, res.getSerializer().getClass());
	}
}
