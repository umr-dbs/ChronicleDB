package de.umr.chronicledb.event.store.tabPlus.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import de.umr.chronicledb.event.store.config.*;
import de.umr.chronicledb.event.store.tabPlus.TABPlusEventStoreLoader;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceLong;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import de.umr.chronicledb.event.store.AggregatedEventStore;
import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.BlockFactoryType;
import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.ByteOrder;
import de.umr.chronicledb.event.store.config.BufferConfigPojo.BufferType;
import de.umr.chronicledb.event.store.config.BufferConfigPojo.EvictionType;
import de.umr.chronicledb.event.store.config.ContainerConfigPojo.CompressionType;
import de.umr.chronicledb.event.store.config.ContainerConfigPojo.ContainerType;
import de.umr.chronicledb.event.store.tabPlus.config.TABPlusEventStoreConfigPojo.Implementation;
import de.umr.chronicledb.event.util.TestUtil;
import de.umr.chronicledb.io.util.IOUtil;
import de.umr.event.Event;
import de.umr.event.impl.SimpleEvent;
import de.umr.event.schema.Attribute.DataType;


/**
 * 
 */
public class EventTABPlusLoaderTest {
	
	private static final Path				dir			= TestUtil.TEST_ROOT_DIR.resolve("tabPlusConfig");

	private static final String				name		= "test";
	
	/**
	 * @throws java.lang.Exception
	 */
	@Before
	public void setUp() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	/**
	 * @throws java.lang.Exception
	 */
	@After
	public void tearDown() throws Exception {
		IOUtil.deleteDirectoryRecursively(dir);
	}

	@Test
	public void testCreateAndLoadTree() throws IOException {
		
		EventSchemaConfigPojo sp = new EventSchemaConfigPojo( List.of(
			new AttributeConfigPojo("A1", DataType.INTEGER, true),
			new AttributeConfigPojo("A2", DataType.DOUBLE, false),
			new AttributeConfigPojo("A3", DataType.STRING, true),
			new AttributeConfigPojo("A4", DataType.FLOAT, false),
			new AttributeConfigPojo("A5", DataType.SHORT, true)
		));
		
		LightweightConfigPojo lwcp = new LightweightConfigPojo(
			List.of("count"),
			List.of(
				new LightweightAttributeConfigPojo("A1", List.of("count", "sum", "min", "max")),
				new LightweightAttributeConfigPojo("A2", List.of("count", "sum", "min", "max")),
				new LightweightAttributeConfigPojo("A4", List.of("count", "sum", "min", "max"))
			)
		);
		
		BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, false, ByteOrder.LITTLE_ENDIAN);
		
		BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
		
		ContainerConfigPojo ccp = new ContainerConfigPojo(
			ContainerType.MACRO_BLOCK, 
			8192, 
			false,
			false,
			CompressionType.LZ4,
			false,
			8192*4, 
			0.1f, 
			1337, 
			42);
		
		OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);

		List<SecondaryIndexConfigPojo> sidxs = List.of(
				new SecondaryIndexConfigPojo( "A1", SecondaryIndexConfigPojo.Type.BPLUS, new ContainerConfigPojo(), new BufferConfigPojo() )
		);
		
		TABPlusEventStoreConfigPojo config = new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.1f, sp, lwcp, bcp, ccp, bfcp, oooc, sidxs);
		SystemTimeSequenceProvider systemtimeSequenceProvider = new SystemTimeSequenceLong();
		systemtimeSequenceProvider.loadSystemTimeSequence(-1L);

		Event insert = new SimpleEvent(new Object[] {1,1.0,"1",1.0f,(short)1}, 42L);
		try ( AggregatedEventStore aidx = TABPlusEventStoreLoader.create(dir, name, config, systemtimeSequenceProvider) ) {
			aidx.insert(insert);
			
			try ( var sc = aidx.scan().open() ) {
				Assert.assertTrue(sc.hasNext());
				Assert.assertEquals(insert,sc.next());
				Assert.assertFalse(sc.hasNext());
			}
		}
		
		try ( AggregatedEventStore aidx = TABPlusEventStoreLoader.load(dir, name, systemtimeSequenceProvider) ) {
			try ( var sc = aidx.scan().open() ) {
				Assert.assertTrue(sc.hasNext());
				Assert.assertEquals(insert,sc.next());
				Assert.assertFalse(sc.hasNext());
			}
		}
	}
	
	@Test(expected = IOException.class)
	public void testCreateExistingTree() throws IOException {
		EventSchemaConfigPojo sp = new EventSchemaConfigPojo( List.of(
			new AttributeConfigPojo("A1", DataType.INTEGER, true),
			new AttributeConfigPojo("A2", DataType.DOUBLE, false),
			new AttributeConfigPojo("A3", DataType.STRING, true),
			new AttributeConfigPojo("A4", DataType.FLOAT, false),
			new AttributeConfigPojo("A5", DataType.SHORT, true)
		));
		
		LightweightConfigPojo lwcp = new LightweightConfigPojo(
			List.of("count"),
			List.of(
				new LightweightAttributeConfigPojo("A1", List.of("count", "sum", "min", "max")),
				new LightweightAttributeConfigPojo("A2", List.of("count", "sum", "min", "max")),
				new LightweightAttributeConfigPojo("A4", List.of("count", "sum", "min", "max"))
			)
		);
		
		BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, false, ByteOrder.LITTLE_ENDIAN);
		
		BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
		
		ContainerConfigPojo ccp = new ContainerConfigPojo(
			ContainerType.MACRO_BLOCK, 
			8192, 
			false, 
			false,
			CompressionType.LZ4,
			false,
			8192*4, 
			0.1f, 
			1337, 
			42);
		
		OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);

		List<SecondaryIndexConfigPojo> sidxs = List.of(
				new SecondaryIndexConfigPojo( "A1", SecondaryIndexConfigPojo.Type.BPLUS, new ContainerConfigPojo(), new BufferConfigPojo() )
		);

		TABPlusEventStoreConfigPojo config = new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.1f, sp, lwcp, bcp, ccp, bfcp, oooc, sidxs);

		SystemTimeSequenceProvider systemtimeSequenceProvider = new SystemTimeSequenceLong();

		try ( AggregatedEventStore aidx = TABPlusEventStoreLoader.create(dir, name, config, systemtimeSequenceProvider) ) {
		}
		
		try ( AggregatedEventStore aidx = TABPlusEventStoreLoader.create(dir, name, config, systemtimeSequenceProvider) ) {
		}
	}
	
	@Test(expected = IOException.class)
	public void testLoadNonExistingTree() throws IOException {
		try ( AggregatedEventStore aidx = TABPlusEventStoreLoader.load(dir, name, new SystemTimeSequenceLong()) ) {
		}
	}

}
