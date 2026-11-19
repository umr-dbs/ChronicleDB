package de.umr.chronicledb.index.tabplus.aggregation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.MethodDescription.ForLoadedMethod;
import net.bytebuddy.dynamic.DynamicType.Loaded;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.Implementation.Composable;
import net.bytebuddy.implementation.MethodCall;
import net.bytebuddy.implementation.bytecode.constant.IntegerConstant;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.matcher.ElementMatchers;

/**
 * A bulk aggregatror computes the values for the defined materialized
 * aggregates of an {@link AbstractTABPlusTree}. For a specific combination of
 * aggregates, a tailored implementation is generated.
 */
abstract class BulkAggregator<Value> {

	/** The accumulator */
	protected final Object[]	work;

	/**
	 * Creates a new BulkAggregator instance
	 * 
	 * @param aggregateCount
	 *            The number of aggregates.
	 */
	protected BulkAggregator(int aggregateCount) {
		this.work = new Object[aggregateCount];
	}

	/**
	 * Called for the first value.
	 * 
	 * @param first
	 *            The first value of the sequence.
	 */
	public final BulkAggregator<Value> init(Value first) {
		lift(first);
		return this;
	}

	/**
	 * @return The accumulated aggregates.
	 */
	public final Object[] close() {
		return work;
	}

	/**
	 * Updates the accumulator with the given value.
	 * 
	 * @param next
	 *            The value to update the accumulator with.
	 */
	public abstract void update(Value next);

	/**
	 * Computes the initial value for all aggregates.
	 * 
	 * @param fst
	 *            The first value to apply the aggregates to.
	 */
	protected abstract void lift(Value fst);

	/**
	 * Helper to assign the given value to the accumulator.
	 * 
	 * @param index
	 *            The accumulator index to use.
	 * @param result
	 *            The value to store.
	 */
	protected final void assign(final int index, final Object result) {
		work[index] = result;
	}

	/**
	 * Helper to retrieves a value from the accumulator.
	 * 
	 * @param index
	 *            The index of the value within the accumulator
	 * @return The retrieved value.
	 */
	protected final Object get(final int index) {
		return work[index];
	}

	/* ********************************************************************
	 * 
	 * STATICS
	 * 
	 * ********************************************************************/

	/**
	 * An noop aggregator in case no aggregates are defined.
	 */
	@SuppressWarnings("rawtypes")
	private static final BulkAggregator									EMPTY		= new BulkAggregator(0) {

																						@Override
																						public void update(
																							Object next) {
																						}

																						@Override
																						protected void lift(
																							Object fst) {
																						}
																					};

	/** The cache for compiled implementations */
	@SuppressWarnings("rawtypes")
	private static final Map<String, Class<? extends BulkAggregator>>	CLASS_CACHE	= new HashMap<>();
	
	/**
	 * Creates a tailored {@link BulkAggregator} implementation for the given aggregates.
	 * @param <T> The value type.
	 * @param aggregates The aggregates to compile the aggregator for.
	 * @return A tailored {@link BulkAggregator} implementation for the given aggregates.
	 */
	public static <T> BulkAggregator<T> create(List<Aggregate<T,?,?>> aggregates) {
		return createFactory(aggregates).get();
	}
	
	/**
	 * Creates a BulkAggregator factory for the given list of aggregates.
	 * @param <T> The value type.
	 * @param aggregates The aggregates.
	 * @return A BulkAggregator factory for the given list of aggregates.
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static <T> Supplier<BulkAggregator<T>> createFactory(List<Aggregate<T,?,?>> aggregates) {
		if ( aggregates.isEmpty() )
			return () -> EMPTY;
		
		
		StringBuilder id = new StringBuilder();
		for (Aggregate<T,?,?> agg : aggregates) {
			id.append(':')
				.append(agg.getId())
				.append(agg.getClass());
		}

		final Class<? extends BulkAggregator> clazz = CLASS_CACHE.computeIfAbsent(id.toString(), key -> compileAggregator(aggregates));
		
		final int aggregateCount = aggregates.size();
		
		return () -> {
			try {
				return clazz.getConstructor(int.class).newInstance(aggregateCount);
			}
			catch (InstantiationException | IllegalAccessException | IllegalArgumentException
					| InvocationTargetException | NoSuchMethodException | SecurityException ex) {
				throw new UnsupportedOperationException("Cannot instantiate aggreagtor", ex);
			}
		};
			
	}

	/**
	 * Generates a tailored aggregator implementation for the given aggregates.
	 * @param aggregates The aggregates.
	 * @return A tailored aggregator implementation for the given aggregates.
	 */
	@SuppressWarnings("rawtypes")
	private static <T> Class<? extends BulkAggregator> compileAggregator(final List<Aggregate<T,?,?>> aggregates) {
		try {
			Loaded<BulkAggregator> loaded = new ByteBuddy()
				.subclass(BulkAggregator.class)
				.modifiers(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL)
				.method(ElementMatchers.named("lift"))
				.intercept(createLiftMethod(aggregates))
				.method(ElementMatchers.named("update"))
				.intercept(createUpdateMethod(aggregates))
				.make()
				.load(BulkAggregator.class.getClassLoader(), ClassLoadingStrategy.Default.INJECTION);
			//				loaded.saveIn(Paths.get("target/classes").toFile());
			return loaded.getLoaded();
		}
		catch (NoSuchMethodException | SecurityException e) {
			throw new UnsupportedOperationException("Cannot compile aggreagtor", e);
		}
	}

	/**
	 * Creates an implementation of the {@link BulkAggregator#lift(Object)} method for the given
	 * aggregates.
	 * @param aggregates The aggregates.
	 * @return An implementation of the {@link BulkAggregator#lift(Object)} method for the given aggregates.
	 * @throws NoSuchMethodException If one of the aggregates does not define a proper {@link Aggregate#lift(Object)} method.
	 * @throws SecurityException If the {@link Aggregate#lift(Object)} method of one of the aggregates is not accessible.
	 */
	@SuppressWarnings("rawtypes")
	private static <T> Implementation createLiftMethod(final List<Aggregate<T,?,?>> aggregates)
		throws NoSuchMethodException, SecurityException {
		Composable result = null;

		int index = 0;
		for (Aggregate agg : aggregates) {
			// This creates an "assign(index, lift(value))" call

			// Lift
			Method lift = Aggregate.class.getDeclaredMethod("lift", Object.class);
			MethodDescription ld = new ForLoadedMethod(lift);
			MethodCall lc = MethodCall
				.invoke(ld)
				.on(agg, Aggregate.class)
				.withArgument(0);

			// Assign
			Method assign = BulkAggregator.class.getDeclaredMethod("assign", int.class, Object.class);
			MethodDescription ad = new ForLoadedMethod(assign);

			MethodCall ac = MethodCall
				.invoke(ad)
				.with(IntegerConstant.forValue(index), Integer.TYPE)
				.withMethodCall(lc);

			if ( result == null )
				result = ac;
			else
				result = result.andThen(ac);
			index++;
		}
		return result;
	}

	/**
	 * Creates an implementation of the {@link BulkAggregator#update(Object)} method for the given
	 * aggregates.
	 * @param aggregates The aggregates.
	 * @return An implementation of the {@link BulkAggregator#update(Object)} method for the given aggregates.
	 * @throws NoSuchMethodException If one of the aggregates does not define a proper {@link Aggregate#merge(Object, Object)} method.
	 * @throws SecurityException If the {@link Aggregate#merge(Object, Object)} method of one of the aggregates is not accessible.
	 */
	@SuppressWarnings("rawtypes")
	private static <T> Implementation createUpdateMethod(final List<Aggregate<T,?,?>> aggregates)
		throws NoSuchMethodException, SecurityException {
		Composable result = null;

		int index = 0;
		for (Aggregate agg : aggregates) {
			// This creates a assign(index, merge(get(index),lift(value))) call

			// Get
			Method get = BulkAggregator.class.getDeclaredMethod("get", int.class);
			MethodDescription gd = new ForLoadedMethod(get);
			MethodCall gc = MethodCall.invoke(gd).with(IntegerConstant.forValue(index), Integer.TYPE);

			// Lift
			Method lift = Aggregate.class.getDeclaredMethod("lift", Object.class);
			MethodDescription ld = new ForLoadedMethod(lift);
			MethodCall lc = MethodCall
				.invoke(ld)
				.on(agg, Aggregate.class)
				.withArgument(0);

			// Merge
			Method merge = Aggregate.class.getDeclaredMethod("merge", Object.class, Object.class);
			MethodDescription md = new ForLoadedMethod(merge);
			MethodCall mc = MethodCall
				.invoke(md)
				.on(agg, Aggregate.class)
				.withMethodCall(gc)
				.withMethodCall(lc);

			// Assign
			Method assign = BulkAggregator.class.getDeclaredMethod("assign", int.class, Object.class);
			MethodDescription ad = new ForLoadedMethod(assign);

			MethodCall ac = MethodCall
				.invoke(ad)
				.with(IntegerConstant.forValue(index), Integer.TYPE)
				.withMethodCall(mc);

			if ( result == null )
				result = ac;
			else
				result = result.andThen(ac);
			index++;
		}
		return result;
	}

}
