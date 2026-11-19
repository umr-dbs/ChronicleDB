package de.umr.chronicledb.event.store.tabPlus.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.umr.chronicledb.event.store.config.*;
import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.BlockFactoryType;
import de.umr.chronicledb.event.store.config.BlockFactoryConfigPojo.ByteOrder;
import de.umr.chronicledb.event.store.config.BufferConfigPojo.BufferType;
import de.umr.chronicledb.event.store.config.BufferConfigPojo.EvictionType;
import de.umr.chronicledb.event.store.config.ContainerConfigPojo.CompressionType;
import de.umr.chronicledb.event.store.config.ContainerConfigPojo.ContainerType;
import de.umr.chronicledb.event.store.tabPlus.config.TABPlusEventStoreConfigPojo.Implementation;
import de.umr.event.schema.Attribute.DataType;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.List;


/**
 * 
 */
public class TABPlustEventStoreConfigPojoTest {

	@Test
	public void testReadWrite() throws IOException {
		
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
		
		BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, true, ByteOrder.LITTLE_ENDIAN);
		
		BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
		
		ContainerConfigPojo ccp = new ContainerConfigPojo(
			ContainerType.MACRO_BLOCK, 
			8192, 
			true, 
			false,
			CompressionType.LZ4,
			false,
			8192*4, 
			0.1f, 
			1337, 
			42);
		
		OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);

		SecondaryIndexConfigPojo sicp = new SecondaryIndexConfigPojo(
				"A1",
				SecondaryIndexConfigPojo.Type.BPLUS,
				new ContainerConfigPojo(
						ContainerType.BLOCK_FILE,
						8192,
						false,
						false
				),
				new BufferConfigPojo(
						BufferType.MAP,
						EvictionType.FIFO,
						42
				)
		);
		
		TABPlusEventStoreConfigPojo config = new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.1f, sp, lwcp, bcp, ccp, bfcp, oooc, List.of(sicp));
		
		ObjectMapper objectMapper = new ObjectMapper();
		String serialized = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(config);
		
		
		TABPlusEventStoreConfigPojo deserialized = objectMapper.readerFor(TABPlusEventStoreConfigPojo.class).readValue(serialized);
		
		Assert.assertEquals(config, deserialized);
	}
	
	@Test
	public void testMissingPrimitive() throws JsonProcessingException {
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
		
		BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, true, ByteOrder.LITTLE_ENDIAN);
		
		BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
		
		ContainerConfigPojo ccp = new ContainerConfigPojo(
			ContainerType.MACRO_BLOCK, 
			8192, 
			true, 
			false,
			CompressionType.LZ4,
			false,
			8192*4, 
			0.1f, 
			1337, 
			42);
		
		OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);
		
		TABPlusEventStoreConfigPojo config = new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.2f, sp, lwcp, bcp, ccp, bfcp, oooc, List.of());
		
		ObjectMapper objectMapper = new ObjectMapper();
		String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(config);
		
		ObjectNode jn = (ObjectNode) objectMapper.readTree(json);
		jn.remove("nodeSpare");
		
		TABPlusEventStoreConfigPojo restored = objectMapper.treeToValue(jn, TABPlusEventStoreConfigPojo.class);
		
		Assert.assertEquals(0.1f, restored.getNodeSpare(), 1e-5);
	}
	
	@Test
	public void testMissingObject() throws JsonProcessingException {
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
		
		BlockFactoryConfigPojo bfcp = new BlockFactoryConfigPojo(BlockFactoryType.BYTE_BUFFER, true, ByteOrder.LITTLE_ENDIAN);
		
		BufferConfigPojo bcp = new BufferConfigPojo(BufferType.MAP, EvictionType.FIFO, 42);
		
		ContainerConfigPojo ccp = new ContainerConfigPojo(
			ContainerType.MACRO_BLOCK, 
			8192, 
			true, 
			false,
			CompressionType.LZ4,
			false,
			8192*4, 
			0.1f, 
			1337, 
			42);
		
		OutOfOrderConfigPojo oooc = OutOfOrderConfigPojo.inMemory(500);
		
		TABPlusEventStoreConfigPojo config = new TABPlusEventStoreConfigPojo(Implementation.SINGLE_THREADED, 0.2f, sp, lwcp, bcp, ccp, bfcp, oooc, List.of());
		
		ObjectMapper objectMapper = new ObjectMapper();
		String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(config);
		
		ObjectNode jn = (ObjectNode) objectMapper.readTree(json);
		jn.remove("lightweightConfig");
		
		TABPlusEventStoreConfigPojo restored = objectMapper.treeToValue(jn, TABPlusEventStoreConfigPojo.class);
		
		Assert.assertEquals(new LightweightConfigPojo(), restored.getLightweightConfig());
	}
}
