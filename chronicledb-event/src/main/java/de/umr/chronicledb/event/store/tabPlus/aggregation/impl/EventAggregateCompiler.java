package de.umr.chronicledb.event.store.tabPlus.aggregation.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregateImpl;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregateProvider;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.GlobalAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global.GlobalAggregateProvider;
import de.umr.chronicledb.index.tabplus.aggregation.PersistentAggregate;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import de.umr.event.Event;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType.Loaded;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.MethodCall;
import net.bytebuddy.implementation.MethodDelegation;
import net.bytebuddy.implementation.bytecode.constant.IntegerConstant;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.matcher.ElementMatchers;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * A compiler that compiles {@link EventAggregate event aggregates} into
 * executable aggregates applicable within the {@link AbstractTABPlusTree}.
 * Compiled aggregates are cached, thus a dedicated compiler is needed per event
 * schema. New aggregates can be added by implementing one of the
 * {@link GlobalAggregateProvider} or {@link AttributeAggregateProvider}
 * interfaces. They are automatically discovered by Java's {@link ServiceLoader}
 * mechanism. For convenience, new aggregates should also provide an
 * implementation of {@link GlobalAggregate} or {@link AttributeAggregate} in
 * order to easily specify them within an index configuration.
 */
public class EventAggregateCompiler {

	/** The cache for generated classes */
	private static final Map<String, Class<? extends Aggregate<SystemTimeEvent, Object, Object>>>	CLASS_CACHE	= new HashMap<>();

	/** Discovered compilers for aggregates over {@link Event} instances. */
	private final Map<String, GlobalAggregateProvider>									globalProviders;

	/** Discovered compilers for attribute based aggregates */
	private final Map<String, AttributeAggregateProvider>								attributeProviders;

	/** Caches compiled aggregates */
	private final Map<String, PersistentAggregate<SystemTimeEvent, ?, ?>>					cache;

	/** The event schema */
	private final EventSchema															schema;

	/**
	 * Creates a new EventAggregateCompiler instance. Therefore all available
	 * aggregate implementations are looked up via JAVA's {@link ServiceLoader}
	 * mechanism.
	 * 
	 * @param schema
	 *            The event schema this compiler operates on.
	 */
	public EventAggregateCompiler(EventSchema schema) {
		this.globalProviders = new HashMap<>();
		this.attributeProviders = new HashMap<>();
		this.cache = new HashMap<>();
		this.schema = schema;

		ServiceLoader<GlobalAggregateProvider> globalLoader = ServiceLoader.load(GlobalAggregateProvider.class);
		for (GlobalAggregateProvider provider : globalLoader) {
			if ( globalProviders.put(provider.aggregateId().toUpperCase(), provider) != null ) {
				throw new IllegalStateException("Duplicate global aggregate id: " + provider.aggregateId());
			}
		}

		ServiceLoader<AttributeAggregateProvider> attributeLoader =
			ServiceLoader.load(AttributeAggregateProvider.class);
		for (AttributeAggregateProvider provider : attributeLoader) {
			if ( attributeProviders.put(provider.aggregateId().toUpperCase(), provider) != null ) {
				throw new IllegalStateException("Duplicate attribute aggregate id: " + provider.aggregateId());
			}
		}
	}

	/**
	 * Retrieves the description of a {@link GlobalAggregate} based on its
	 * unique id.
	 * 
	 * @param id
	 *            The unique id of the aggregate.
	 * @return The description of the aggregate for the given id.
	 */
	public GlobalAggregate globalAggregateById(String id) {
		GlobalAggregateProvider provider = globalProviders.get(id.toUpperCase());
		if ( provider == null )
			throw new IllegalArgumentException(
				String.format("Unknown global aggregate: %s.", id));
		else
			return provider.newInstance();
	}

	/**
	 * Retrieves the description of an {@link AttributeAggregate} based on its
	 * unique id.
	 * 
	 * @param id
	 *            The unique id of the aggregate.
	 * @return The description of the aggregate for the given id.
	 */
	public AttributeAggregate attributeAggregateById(String attribute, String id) {
		AttributeAggregateProvider provider = attributeProviders.get(id.toUpperCase());
		if ( provider == null )
			throw new IllegalArgumentException(
				String.format("Unknown attribute aggregate: %s.", id));
		else
			return provider.newInstance(attribute);
	}

	/**
	 * Compiles the given aggregate description and returns the corresponding
	 * {@link PersistentAggregate}.
	 * 
	 * @param aggregate
	 *            The aggregate to compile.
	 * @return The compiled aggregate.
	 */
	public PersistentAggregate<SystemTimeEvent, ?, ?> compile(final EventAggregate aggregate) {
		return cache.computeIfAbsent(aggregate.getInstanceId(), key -> {
			if ( aggregate instanceof GlobalAggregate )
				return compile(((GlobalAggregate) aggregate));
			else if ( aggregate instanceof AttributeAggregate ) {
				return compile(((AttributeAggregate) aggregate));
			}
			else {
				throw new IllegalArgumentException(
					String.format("Unsupported event aggregate: %s:%s", aggregate, aggregate.getClass()));
			}
		});
	}

	/**
	 * Compiles the given global aggregate.
	 * 
	 * @param aggregate
	 *            The aggregate to compile.
	 * @return A compiled version of the given predicate.
	 */
	private PersistentAggregate<SystemTimeEvent, ?, ?> compile(GlobalAggregate aggregate) {
		GlobalAggregateProvider provider = globalProviders.get(aggregate.getAggregateId().toUpperCase());
		if ( provider == null )
			throw new IllegalArgumentException(
				String.format("Unknown global aggregate: %s.", aggregate.getAggregateId()));
		else
			return provider.create(schema);
	}

	/**
	 * Compiles the given attribute aggregate.
	 * 
	 * @param aggregate
	 *            The aggregate to compile.
	 * @return A compiled version of the given predicate.
	 */
	@SuppressWarnings({ "rawtypes", "unchecked" })
	private PersistentAggregate<SystemTimeEvent, ?, ?> compile(AttributeAggregate aggregate) {
		AttributeAggregateProvider provider = attributeProviders.get(aggregate.getAggregateId().toUpperCase());
		if ( provider == null )
			throw new IllegalArgumentException(
				String.format("Unknown attribute aggregate: %s.", aggregate.getAggregateId()));
		else {
			final Attribute attribute = schema.byName(aggregate.getAttribute());
			final int attributeIndex = schema.getAttributeIndex(aggregate.getAttribute());
			AttributeAggregateImpl impl = provider.create(attribute);
			return new PersistentAggregate<>(getAttributeAggregate(attribute, attributeIndex, impl),
				impl.getSerializer());
		}
	}

	/**
	 * Wraps the given {@link AttributeAggregateImpl}. The wrapper retrieves the
	 * corresponding attribute from a given event and passes it to the
	 * implementation.
	 * 
	 * @param attribute
	 *            The attribute the aggregate is defined on.
	 * @param attributeIndex
	 *            The index of the attribute within events of the stream.
	 * @param impl
	 *            The aggregate implementation.
	 * @return A corresponding aggregate applicable to events.
	 */
	private Aggregate<SystemTimeEvent, ?, ?> getAttributeAggregate(Attribute attribute, int attributeIndex,
		AttributeAggregateImpl<?, ?, ?> impl) {
		String id = attribute.getType() + ":" + attribute.isNullable() + ":" + attributeIndex + ":" + impl.getClass();
		try {
			return CLASS_CACHE.computeIfAbsent(id, key -> {
				if ( attribute.isNullable() )
					return compileAttributeAggreate(attribute, attributeIndex, impl);
				else
					return compileNonNullAttributeAggreate(attribute, attributeIndex, impl);
			}).getConstructor().newInstance();
		}
		catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException
			| NoSuchMethodException | SecurityException e) {
			throw new RuntimeException("Could not compile attribute aggregate.", e);
		}

	}

	/**
	 * Creates an implementation of the {@link Aggregate} interface for the
	 * given attribute aggregate for non-null attributes.
	 * 
	 * @param attrib
	 *            The attribute.
	 * @param attributeIndex
	 *            The index of the attribute within events of the stream.
	 * @param impl
	 *            The aggregate implementation.
	 * @return An implementation of the {@link Aggregate} interface for the
	 *         given attribute aggregate for non-null attributes.
	 */
	@SuppressWarnings("unchecked")
	private Class<? extends Aggregate<SystemTimeEvent, Object, Object>> compileNonNullAttributeAggreate(Attribute attrib,
		int attributeIndex, AttributeAggregateImpl<?, ?, ?> impl) {
		try {

			Method getValue = Event.class.getMethod("get", int.class, Class.class);
			MethodCall gvc = MethodCall.invoke(getValue)
				.onArgument(0)
				.with(IntegerConstant.forValue(attributeIndex), Integer.TYPE)
				.with(attrib.getType().getJavaType());

			Method lift = Aggregate.class.getMethod("lift", Object.class);
			MethodCall liftCall = MethodCall.invoke(lift)
				.on(impl, Aggregate.class)
				.withMethodCall(gvc);

			Loaded<Aggregate<SystemTimeEvent, Object, Object>> loaded = (Loaded<Aggregate<SystemTimeEvent, Object, Object>>) new ByteBuddy()
				.subclass(TypeDescription.Generic.Builder
					.parameterizedType(Aggregate.class, List.of(Event.class, Object.class, Object.class)).build())
				.modifiers(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL)
				.method(ElementMatchers.named("lift"))
				.intercept(liftCall)
				.method(ElementMatchers.named("merge"))
				.intercept(MethodDelegation.to(impl, Aggregate.class))
				.method(ElementMatchers.named("lower"))
				.intercept(MethodDelegation.to(impl, Aggregate.class))
				.method(ElementMatchers.named("getId"))
				.intercept(MethodDelegation.to(impl, Aggregate.class))
				.make()
				.load(EventAggregateCompiler.class.getClassLoader());
			//			loaded.saveIn(Paths.get("target/classes").toFile());
			return loaded.getLoaded();
		}
		catch (SecurityException | NoSuchMethodException e) {
			throw new RuntimeException("Could not compile attribute aggregate.", e);
		}
	}

	/**
	 * Creates an implementation of the {@link Aggregate} interface for the
	 * given attribute aggregate for nullable attributes.
	 * 
	 * @param attrib
	 *            The attribute.
	 * @param attributeIndex
	 *            The index of the attribute within events of the stream.
	 * @param impl
	 *            The aggregate implementation.
	 * @return An implementation of the {@link Aggregate} interface for the
	 *         given attribute aggregate for nullable attributes.
	 */
	private Class<? extends NullableAttributeAggregate> compileAttributeAggreate(Attribute attrib, int attributeIndex,
		AttributeAggregateImpl<?, ?, ?> impl) {
		try {
			Method getValue = Event.class.getMethod("get", int.class, Class.class);
			MethodCall gvc = MethodCall.invoke(getValue)
				.onArgument(0)
				.with(IntegerConstant.forValue(attributeIndex), Integer.TYPE)
				.with(attrib.getType().getJavaType());

			Method lift = Aggregate.class.getMethod("lift", Object.class);
			MethodCall liftCall = MethodCall.invoke(lift)
				.on(impl, Aggregate.class)
				.withAllArguments();

			Method merge = Aggregate.class.getMethod("merge", Object.class, Object.class);
			MethodCall mergeCall = MethodCall.invoke(merge)
				.on(impl, Aggregate.class)
				.withAllArguments();

			Method lower = Aggregate.class.getMethod("lower", Object.class);
			MethodCall lowerCall = MethodCall.invoke(lower)
				.on(impl, Aggregate.class)
				.withAllArguments();

			Loaded<NullableAttributeAggregate> loaded = new ByteBuddy()
				.subclass(NullableAttributeAggregate.class)
				.modifiers(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL)
				.method(ElementMatchers.named("doGet"))
				.intercept(gvc)
				.method(ElementMatchers.named("doLift"))
				.intercept(liftCall)
				.method(ElementMatchers.named("doMerge"))
				.intercept(mergeCall)
				.method(ElementMatchers.named("doLower"))
				.intercept(lowerCall)
				.method(ElementMatchers.named("getId"))
				.intercept(MethodDelegation.to(impl, Aggregate.class))
				.make()
				.load(EventAggregateCompiler.class.getClassLoader(), ClassLoadingStrategy.Default.INJECTION);
			//			loaded.saveIn(Paths.get("target/classes").toFile());
			return loaded.getLoaded();
		}
		catch (SecurityException | NoSuchMethodException e) {
			throw new RuntimeException("Could not compile attribute aggregate.", e);
		}
	}

	/**
	 * Base class for nullable aggregate implementation. This implementation
	 * performs null checks in the corresponding methods and delegates values to
	 * the aggregate implementation only if they are not null.
	 */
	static abstract class NullableAttributeAggregate implements Aggregate<SystemTimeEvent, Object, Object> {

		/**
		 * Creates a new NullableAttributeAggregate
		 * instance
		 */
		public NullableAttributeAggregate() {
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final Object lift(SystemTimeEvent in) {
			Object value = doGet(in);
			return (value == null) ? null : doLift(value);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final Object merge(Object left, Object right) {
			if ( left == null )
				return right;
			else if ( right == null )
				return left;
			else
				return doMerge(left, right);
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public final Object lower(Object in) {
			return (in == null) ? null : doLower(in);
		}

		/**
		 * Retrieves the relevant attribute value from the given event.
		 * @param event The event.
		 * @return The relevant attribute value from the given event.
		 */
		protected abstract Object doGet(Event event);

		/**
		 * The actual lift function. This method receives non-null values only
		 * @param in The input attribute value.
		 * @return The lifted value.
		 */
		protected abstract Object doLift(Object in);

		/**
		 * The actual merge function. This method receives non-null values only
		 * @param left The first value to merge.
		 * @param right The second value to merge.
		 * @return The merged value.
		 */
		protected abstract Object doMerge(Object left, Object right);

		/**
		 * The actual lower function. This method receives non-null values only
		 * @param in The value to lower.
		 * @return The lowered input value.
		 */
		protected abstract Object doLower(Object in);
	}

	/**
	 * @return the schema
	 */
	public EventSchema getSchema() {
		return this.schema;
	}
}
