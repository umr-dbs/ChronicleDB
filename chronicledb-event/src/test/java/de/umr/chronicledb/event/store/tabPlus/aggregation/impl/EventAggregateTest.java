package de.umr.chronicledb.event.store.tabPlus.aggregation.impl;

import org.junit.Assert;
import org.junit.Test;

/**
 * 
 */
public class EventAggregateTest {

	@Test
	public void testEquals() {
		EventAggregate ea1 = new EventAggregate("COUNT") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};

		EventAggregate ea2 = new EventAggregate("COUNT") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};

		EventAggregate ea3 = new EventAggregate("COUNT1") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};

		Assert.assertEquals(ea1, ea2);
		Assert.assertEquals(ea1, ea1);
		Assert.assertNotEquals(ea1, ea3);
		Assert.assertNotEquals(ea2, ea3);

		Assert.assertNotEquals(ea1, null);
		Assert.assertNotEquals(ea1, new Object());
	}

	@Test
	public void testHashCode() {

		EventAggregate ea1 = new EventAggregate("COUNT") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};

		EventAggregate ea2 = new EventAggregate("COUNT") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};
		Assert.assertEquals(ea1.hashCode(), ea2.hashCode());
	}

	@Test
	public void testToString() {
		EventAggregate ea1 = new EventAggregate("COUNT") {

			@Override
			protected String getInstanceId() {
				return getAggregateId();
			}
		};

		Assert.assertEquals("COUNT", ea1.toString());
	}

}
