package de.umr.chronicledb.event.serialization;

import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.serialization.primitives.GeometrySerializer;
import de.umr.chronicledb.common.serialization.primitives.StringSerializer;
import de.umr.chronicledb.event.store.event.SimpleSystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.event.Event;
import de.umr.event.impl.SimpleEvent;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.Attribute.DataType;
import de.umr.event.schema.EventSchema;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.MethodDescription.ForLoadedMethod;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.Implementation.Composable;
import net.bytebuddy.implementation.MethodCall;
import net.bytebuddy.implementation.bytecode.constant.IntegerConstant;
import net.bytebuddy.matcher.ElementMatchers;
import org.locationtech.jts.geom.Geometry;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Serializes events to a sequence of bytes. The general binary layout of an
 * event is as follows:
 * <table>
 * <thead>
 * <tr>
 * <td>Field</td>
 * <td>Size</td>
 * <td>Comment</td>
 * </tr>
 * </thead> <tbody>
 * <tr>
 * <td>Timestamp</td>
 * <td>8 Bytes (Long)</td>
 * <td>The event's timestamp</td>
 * </tr>
 * <tr>
 * <td>Systemtime</td>
 * <td>8 Bytes (Long)</td>
 * <td>The event's system time</td>
 * </tr>
 * <tr>
 * <td>Nullmap</td>
 * <td>1 Bit per nullable attribute rounded up to full bytes</td>
 * <td>Stores for each nullable attribute, if it actually contains a value or is
 * null.</td>
 * </tr>
 * <tr>
 * <td>Attribtues</td>
 * <td>Variable</td>
 * <td>The content of the event's attributes</td>
 * </tr>
 * </tbody>
 * </table>
 * For every schema, a very own serializer is composed, compiled and cached.
 * This way, the resulting serializers have no loops or branching instructions
 * and can be heavily optimized by the JVM.
 */
//TODO: Think about more efficient boolean serialization
public abstract class SystemTimeEventSerializer implements Serializer<SystemTimeEvent> {

	/**
	 * We use a singleton overflow excetion, since overflows are expected and
	 * excetion generation is expensive. However, this results in a more or less
	 * useless stacktrace.
	 */
	private static final BufferOverflowException		OVERFLOW			= new BufferOverflowException();

	/** The cache for compiled serializers */
	private static final Map<String, SystemTimeEventSerializer>	INSTANCE_CACHE		= new HashMap<>();

	/** The singleton string serializer */
	private static final StringSerializer				STRING_SERIALIZER	= new StringSerializer();

	/** The singleton geometry serializer */
	private static final GeometrySerializer				GEOMETRY_SERIALIZER	= new GeometrySerializer();

	/**
	 * Extracts the timestamp of an event from the given buffer. This method
	 * assume the buffer's position is at the beginning of the serialized event.
	 *
	 * @param src
	 *            The buffer containing the serialized event.
	 * @return The timestamp of the serialized event.
	 */
	public static SystemTimeKey extractKey(ByteBuffer src) {
		return new SystemTimeKey(
				src.getLong(src.position()),
				src.getLong(src.position() + Long.BYTES)
		);
	}

	/**
	 * Creates a {@link Serializer} for the given schema.
	 *
	 * @param schema
	 *            The schema of the to-be-serialized events.
	 * @return A serializer for the given event schema.
	 */
	public static SystemTimeEventSerializer create(EventSchema schema) {

		final StringBuilder id = new StringBuilder();

		for (Attribute a : schema) {
			id.append(a.getType());
			id.append(':').append(a.isNullable());
			id.append(':');
		}

		return INSTANCE_CACHE.computeIfAbsent(id.toString(), key -> {
			try {
				return brew(schema);
			}
			catch (NoSuchMethodException | SecurityException | InstantiationException | IllegalAccessException
					| InvocationTargetException e) {
				throw new RuntimeException("Could not create event serializer.", e);
			}
		});
	}

	/**
	 * Brews a serializer for the given schema.
	 *
	 * @param schema
	 *            The event schema.
	 * @return A serializer instance for the given schema.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 * @throws InstantiationException
	 * @throws IllegalAccessException
	 * @throws IllegalArgumentException
	 * @throws InvocationTargetException
	 */
	private static SystemTimeEventSerializer brew(EventSchema schema) throws NoSuchMethodException, SecurityException,
			InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException {
		Class<? extends SystemTimeEventSerializer> result = null;

		boolean anyNulls = false;
		for (Attribute a : schema)
			anyNulls |= a.isNullable();

		if ( anyNulls ) {
			result = new ByteBuddy().subclass(NullAwareSerializer.class)
					.method(ElementMatchers.named("serializeFields")).intercept(createSerializeMethod(schema))
					.method(ElementMatchers.named("deserializeFields")).intercept(createDeserializeMethod(schema))
					.make().load(SystemTimeEventSerializer.class.getClassLoader()).getLoaded();
		}
		else {
			result = new ByteBuddy().subclass(NonNullSerializer.class).method(ElementMatchers.named("serializeFields"))
					.intercept(createSerializeMethod(schema)).method(ElementMatchers.named("deserializeFields"))
					.intercept(createDeserializeMethod(schema)).make().load(SystemTimeEventSerializer.class.getClassLoader())
					.getLoaded();
		}
		return result.getConstructor(EventSchema.class).newInstance(schema);
	}

	/**
	 * Composes an implementation of
	 * {@link NonNullSerializer#serializeFields(Event, ByteBuffer)}/
	 * {@link NullAwareSerializer#serializeFields(Event, ByteBuffer, int)}
	 * depending on the given schema.
	 *
	 * @param schema
	 *            The event schema.
	 * @return The serializeFields implementation for the given schema.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static Implementation createSerializeMethod(EventSchema schema)
			throws NoSuchMethodException, SecurityException {

		Composable result = null;
		int nullableIndex = 0;

		for (int i = 0; i < schema.getNumAttributes(); i++) {
			Attribute attrib = schema.getAttribute(i);

			MethodCall tmp = createFieldSerializer(i, nullableIndex / Byte.SIZE, nullableIndex % Byte.SIZE, attrib);
			if ( attrib.isNullable() )
				nullableIndex++;

			if ( result == null )
				result = tmp;
			else
				result = result.andThen(tmp);
		}
		return result;
	}

	/**
	 * Composes an implementation of
	 * {@link NonNullSerializer#deserializeFields(Object[], ByteBuffer)}/
	 * {@link NullAwareSerializer#deserializeFields(Object[], ByteBuffer, int)}
	 * depending on the given schema.
	 *
	 * @param s
	 *            The event schema.
	 * @return The serializeFields implementation for the given schema.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static Implementation createDeserializeMethod(EventSchema s)
			throws NoSuchMethodException, SecurityException {
		Composable result = null;
		int nullableIndex = 0;
		for (int i = 0; i < s.getNumAttributes(); i++) {
			MethodCall tmp = createFieldDeserializer(i, nullableIndex / Byte.SIZE, nullableIndex % Byte.SIZE,
					s.getAttribute(i));
			if ( s.getAttribute(i).isNullable() )
				nullableIndex++;

			if ( result == null )
				result = tmp;
			else
				result = result.andThen(tmp);
		}
		return result;
	}

	/*
	 * Instance stuff
	 */

	/** The minimum size in bytes of an event */
	protected final int	minSize;

	/** The number of attributes an event contains */
	protected final int	attributeCount;

	/** The number of bytes used by the nullmap */
	protected final int	nullmapBytes;

	/**
	 * Creates a new EventSerializer instance
	 *
	 * @param schema
	 *            The schema of the events.
	 */
	private SystemTimeEventSerializer(EventSchema schema) {
		this.attributeCount = schema.getNumAttributes();
		int tmpMinSize = Long.BYTES + Long.BYTES;
		int nullAttribs = 0;
		for (Attribute attr : schema) {
			if ( !attr.isNullable() ) {
				tmpMinSize += getMinSize(attr.getType());
			}
			else {
				nullAttribs++;
			}
		}
		this.nullmapBytes = (nullAttribs + Byte.SIZE - 1) / Byte.SIZE;
		this.minSize = tmpMinSize + nullmapBytes;
	}

	/**
	 * Gets the minimum size in bytes required to serialize the given data type.
	 * 
	 * @param type
	 *            The data type.
	 * @return The minimum size in bytes required to serialize the given data
	 *         type.
	 */
	private static int getMinSize(DataType type) {
		switch (type) {
			case BOOLEAN:
				return Byte.BYTES;
			case BYTE:
				return Byte.BYTES;
			case SHORT:
				return Short.BYTES;
			case INTEGER:
				return Integer.BYTES;
			case LONG:
				return Long.BYTES;
			case FLOAT:
				return Float.BYTES;
			case DOUBLE:
				return Double.BYTES;
			case STRING:
				// The length field
				return Short.BYTES;
			case GEOMETRY:
				// Empty geometry
				return Byte.BYTES;
			default:
				throw new IllegalArgumentException(
						String.format("Serialization of %s-attributes not supported.", type));
		}
	}

	/**
	 * A serializer implementation for schemas without any nullable attributes.
	 */
	protected static abstract class NonNullSerializer extends SystemTimeEventSerializer {

		/**
		 * Creates a new EventSerializer.NonNullSerializer instance for the
		 * given schema.
		 * 
		 * @param schema
		 *            The event schema.
		 */
		public NonNullSerializer(EventSchema schema) {
			super(schema);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final void serialize(SystemTimeEvent value, ByteBuffer target) throws BufferOverflowException {
			if ( target.remaining() < minSize )
				throw OVERFLOW;
			target.putLong(value.getT1());
			target.putLong(value.getSystemTime());
			serializeFields(value, target);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final SystemTimeEvent deserialize(ByteBuffer src) throws BufferUnderflowException {
			final long ts = src.getLong();
			final long st = src.getLong();
			final Object[] payload = new Object[attributeCount];
			deserializeFields(payload, src);
			return new SimpleSystemTimeEvent(payload, st, ts);
		}

		/**
		 * Serializes all attributes of the given event to the given buffer.
		 * 
		 * @param event
		 *            The event who's attributes are serialized.
		 * @param target
		 *            The serialization target.
		 */
		protected abstract void serializeFields(Event event, ByteBuffer target);

		/**
		 * Deserializes all attributes from the given buffer into the given
		 * payload array.
		 * 
		 * @param payload
		 *            The payload array.
		 * @param src
		 *            The buffer to deserialize from.
		 */
		protected abstract void deserializeFields(Object[] payload, ByteBuffer src);
	}

	/**
	 * A serializer implementation for schemas with at least one nullable
	 * attribute.
	 */
	protected static abstract class NullAwareSerializer extends SystemTimeEventSerializer {

		/**
		 * Creates a new EventSerializer.NullAwareSerializer instance for the
		 * given schema.
		 * 
		 * @param schema
		 *            The event schema.
		 */
		public NullAwareSerializer(EventSchema schema) {
			super(schema);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final void serialize(SystemTimeEvent value, ByteBuffer target) throws BufferOverflowException {
			if ( target.remaining() < minSize )
				throw OVERFLOW;
			target.putLong(value.getT1());
			target.putLong(value.getSystemTime());
			final int nullmapStart = target.position();
			for (int i = 0; i < nullmapBytes; i++)
				target.put((byte) 0);
			target.position(nullmapStart + nullmapBytes);
			serializeFields(value, target, nullmapStart);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final SystemTimeEvent deserialize(ByteBuffer src) throws BufferUnderflowException {
			final long ts = src.getLong();
			final long st = src.getLong();
			final int nullmapStart = src.position();
			src.position(src.position() + nullmapBytes);

			final Object[] payload = new Object[attributeCount];
			deserializeFields(payload, src, nullmapStart);
			return new SimpleSystemTimeEvent(payload, st, ts);
		}

		/**
		 * Serializes all attributes of the given event to the given buffer.
		 * 
		 * @param event
		 *            The event who's attributes are serialized.
		 * @param target
		 *            The serialization target.
		 * @param nullmapStart
		 *            The absolute position of the first nullmap byte within the
		 *            target buffer.
		 */
		protected abstract void serializeFields(Event event, ByteBuffer target, int nullmapStart);

		/**
		 * Deserializes all attributes from the given buffer into the given
		 * payload array. This method assume that all elements of the payload
		 * are currently null.
		 * 
		 * @param payload
		 *            The payload array.
		 * @param src
		 *            The buffer to deserialize from.
		 * @param nullmapStart
		 *            The absolute position of the first nullmap byte within the
		 *            source buffer.
		 */
		protected abstract void deserializeFields(Object[] payload, ByteBuffer src, int nullmapStart);
	}

	/*
	 * Serialization stuff
	 */

	/**
	 * Creates a method call for the serialization of the given attribute.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            If the given attribute is nullable, this is index of the
	 *            nullmap byte the corresponding bit is stored.
	 * @param nullmapBitIdx
	 *            The position of the nullbit within the nullmap byte.
	 * @param attribute
	 *            The attribute to create the call for.
	 * @return A method call for the serialization of the given attribute.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static MethodCall createFieldSerializer(int index, int nullmapByteIdx, int nullmapBitIdx,
			Attribute attribute) throws NoSuchMethodException, SecurityException {
		MethodDescription md = new ForLoadedMethod(getSerializationMethod(attribute));
		MethodCall result = MethodCall.invoke(md).with(IntegerConstant.forValue(index), Integer.TYPE);
		if ( attribute.isNullable() ) {
			result = result.with(IntegerConstant.forValue(nullmapByteIdx), Integer.TYPE)
					.with(IntegerConstant.forValue(nullmapBitIdx), Integer.TYPE).withAllArguments();
		}
		else {
			result = result.withArgument(0).withArgument(1);
		}

		return result;
	}

	/**
	 * Looks up the serialization method for the given attribute.
	 * 
	 * @param attribute
	 *            The attribute to retrieve the serialization method for.
	 * @return The serialization method for the given attribute.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static Method getSerializationMethod(Attribute attribute) throws NoSuchMethodException, SecurityException {
		Class<SystemTimeEventSerializer> clazz = SystemTimeEventSerializer.class;
		Class<?>[] nonNullParams = { int.class, Event.class, ByteBuffer.class };
		Class<?>[] nullawareParams = { int.class, int.class, int.class, Event.class, ByteBuffer.class, int.class };

		switch (attribute.getType()) {
			case BOOLEAN:
				return clazz.getDeclaredMethod("serializeBoolean",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case LONG:
				return clazz.getDeclaredMethod("serializeLong",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case INTEGER:
				return clazz.getDeclaredMethod("serializeInt",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case DOUBLE:
				return clazz.getDeclaredMethod("serializeDouble",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case FLOAT:
				return clazz.getDeclaredMethod("serializeFloat",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case SHORT:
				return clazz.getDeclaredMethod("serializeShort",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case BYTE:
				return clazz.getDeclaredMethod("serializeByte",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case STRING:
				return clazz.getDeclaredMethod("serializeString",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			case GEOMETRY:
				return clazz.getDeclaredMethod("serializeGeometry",
						attribute.isNullable() ? nullawareParams : nonNullParams);
			default:
				throw new IllegalArgumentException(
						String.format("Serialization of %s-attributes not supported.", attribute.getType()));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Boolean} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeBoolean(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Byte.BYTES )
			throw OVERFLOW;
		if ( event.get(index, Boolean.class) ) {
			target.put((byte) 1);
		}
		else {
			target.put((byte) 0);
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Boolean} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeBoolean(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Byte.BYTES )
				throw OVERFLOW;
			if ( (Boolean) value ) {
				target.put((byte) 1);
			}
			else {
				target.put((byte) 0);
			}
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Long} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeLong(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Long.BYTES )
			throw OVERFLOW;
		target.putLong((Long) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Long} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeLong(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Long.BYTES )
				throw OVERFLOW;
			target.putLong((Long) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Integer} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeInt(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Integer.BYTES )
			throw OVERFLOW;
		target.putInt((Integer) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Integer} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeInt(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Integer.BYTES )
				throw OVERFLOW;
			target.putInt((Integer) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Double} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeDouble(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Double.BYTES )
			throw OVERFLOW;
		target.putDouble((Double) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Double} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeDouble(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Double.BYTES )
				throw OVERFLOW;
			target.putDouble((Double) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Float} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeFloat(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Float.BYTES )
			throw OVERFLOW;
		target.putFloat((Float) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Float} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeFloat(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Float.BYTES )
				throw OVERFLOW;
			target.putFloat((Float) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Short} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeShort(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Short.BYTES )
			throw OVERFLOW;
		target.putShort((Short) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Short} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeShort(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Short.BYTES )
				throw OVERFLOW;
			target.putShort((Short) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Byte} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeByte(int index, Event event, ByteBuffer target) {
		if ( target.remaining() < Byte.BYTES )
			throw OVERFLOW;
		target.put((Byte) event.get(index));
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Byte} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeByte(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null ) {
			if ( target.remaining() < Byte.BYTES )
				throw OVERFLOW;
			target.put((Byte) value);
		}
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link String} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeString(int index, Event event, ByteBuffer target) {
		STRING_SERIALIZER.serialize((String) event.get(index), target);
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link String} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeString(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null )
			STRING_SERIALIZER.serialize((String) value, target);
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a non-null {@link Geometry} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 */
	protected static final void serializeGeometry(int index, Event event, ByteBuffer target) {
		GEOMETRY_SERIALIZER.serialize((Geometry) event.get(index), target);
	}

	/**
	 * Serializes the index-th attribute of the given event to the given buffer
	 * assuming it is a nullable {@link Geometry} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param event
	 *            The event to serialize.
	 * @param target
	 *            The target buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            target buffer.
	 */
	protected static final void serializeGeometry(int index, int nullmapByteIdx, int nullmapBitIdx, Event event,
			ByteBuffer target, int nullmapOffset) {
		final Object value = event.get(index);
		if ( value != null )
			GEOMETRY_SERIALIZER.serialize((Geometry) value, target);
		else {
			final int bytePos = nullmapOffset + nullmapByteIdx;
			target.put(bytePos, (byte) (target.get(bytePos) | ((byte) (1 << (nullmapBitIdx)))));
		}
	}

	/*
	 * Deserialization
	 */

	/**
	 * Creates a method call for the deserialization of the given attribute.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            If the given attribute is nullable, this is index of the
	 *            nullmap byte the corresponding bit is stored.
	 * @param nullmapBitIdx
	 *            The position of the nullbit within the nullmap byte.
	 * @param attribute
	 *            The attribute to create the call for.
	 * @return A method call for the deserialization of the given attribute.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static MethodCall createFieldDeserializer(int index, int nullmapByteIdx, int nullmapBitIdx,
			Attribute attribute) throws NoSuchMethodException, SecurityException {
		MethodDescription md = new ForLoadedMethod(getDeserializationMethod(attribute));
		MethodCall result = MethodCall.invoke(md).with(IntegerConstant.forValue(index), Integer.TYPE);
		if ( attribute.isNullable() ) {
			result = result.with(IntegerConstant.forValue(nullmapByteIdx), Integer.TYPE)
					.with(IntegerConstant.forValue(nullmapBitIdx), Integer.TYPE).withAllArguments();
		}
		else {
			result = result.withArgument(0).withArgument(1);
		}
		return result;
	}

	/**
	 * Looks up the deserialization method for the given attribute.
	 * 
	 * @param attribute
	 *            The attribute to retrieve the serialization method for.
	 * @return The deserialization method for the given attribute.
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 */
	private static Method getDeserializationMethod(Attribute attribute)
			throws NoSuchMethodException, SecurityException {
		Class<SystemTimeEventSerializer> clazz = SystemTimeEventSerializer.class;
		Class<?>[] nonNullParams = { int.class, new Object[0].getClass(), ByteBuffer.class };
		Class<?>[] nullableParams = { int.class, int.class, int.class, new Object[0].getClass(), ByteBuffer.class,
				int.class };

		switch (attribute.getType()) {
			case BOOLEAN:
				return clazz.getDeclaredMethod("deserializeBoolean",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case LONG:
				return clazz.getDeclaredMethod("deserializeLong",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case INTEGER:
				return clazz.getDeclaredMethod("deserializeInt",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case DOUBLE:
				return clazz.getDeclaredMethod("deserializeDouble",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case FLOAT:
				return clazz.getDeclaredMethod("deserializeFloat",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case SHORT:
				return clazz.getDeclaredMethod("deserializeShort",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case BYTE:
				return clazz.getDeclaredMethod("deserializeByte",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case STRING:
				return clazz.getDeclaredMethod("deserializeString",
						attribute.isNullable() ? nullableParams : nonNullParams);
			case GEOMETRY:
				return clazz.getDeclaredMethod("deserializeGeometry",
						attribute.isNullable() ? nullableParams : nonNullParams);
			default:
				throw new IllegalArgumentException(
						String.format("Serialization of %s-attributes not supported.", attribute.getType()));
		}
	}
	
	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Boolean} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeBoolean(int index, Object[] target, ByteBuffer src) {
		target[index] = (src.get() == 0) ? Boolean.FALSE : Boolean.TRUE;
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Boolean} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeBoolean(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = (src.get() == 0) ? Boolean.FALSE : Boolean.TRUE;
		}
	}
	

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Long} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeLong(int index, Object[] target, ByteBuffer src) {
		target[index] = src.getLong();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Long} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeLong(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.getLong();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Integer} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeInt(int index, Object[] target, ByteBuffer src) {
		target[index] = src.getInt();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Integer} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeInt(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.getInt();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Double} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeDouble(int index, Object[] target, ByteBuffer src) {
		target[index] = src.getDouble();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Double} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeDouble(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.getDouble();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Float} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeFloat(int index, Object[] target, ByteBuffer src) {
		target[index] = src.getFloat();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Float} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeFloat(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.getFloat();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Short} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeShort(int index, Object[] target, ByteBuffer src) {
		target[index] = src.getShort();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Short} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeShort(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.getShort();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Byte} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeByte(int index, Object[] target, ByteBuffer src) {
		target[index] = src.get();
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Byte} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeByte(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = src.get();
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link String} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeString(int index, Object[] target, ByteBuffer src) {
		target[index] = STRING_SERIALIZER.deserialize(src);
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link String} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeString(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = STRING_SERIALIZER.deserialize(src);
		}
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a non-null {@link Geometry} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 */
	protected static final void deserializeGeometry(int index, Object[] target, ByteBuffer src) {
		target[index] = GEOMETRY_SERIALIZER.deserialize(src);
	}

	/**
	 * Deserializes the index-th attribute from the given buffer to the given
	 * target array assuming it is a nullable {@link Geometry} value.
	 * 
	 * @param index
	 *            The index of the attribute within the schema.
	 * @param nullmapByteIdx
	 *            The index of the nullmap byte containing the null-bit for the
	 *            given attribute.
	 * @param nullmapBitIdx
	 *            The index of the null bit within the null-byte.
	 * @param target
	 *            The target array.
	 * @param src
	 *            The source buffer.
	 * @param nullmapOffset
	 *            The absolute position of the first null-byte within the given
	 *            source buffer.
	 */
	protected static final void deserializeGeometry(int index, int nullmapByteIdx, int nullmapBitIdx, Object[] target,
			ByteBuffer src, int nullmapOffset) {
		final int offset = nullmapOffset + nullmapByteIdx;
		if ( (src.get(offset) & (byte) (1 << nullmapBitIdx)) == 0 ) {
			target[index] = GEOMETRY_SERIALIZER.deserialize(src);
		}
	}
}
