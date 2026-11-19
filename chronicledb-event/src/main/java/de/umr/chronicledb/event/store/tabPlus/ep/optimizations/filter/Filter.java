package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndexEntry;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.Expression;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.bindings.Bindings;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Interface for mapping a specific predicate to an SMA or SI filter.
 *
 * @param <T> The type of the predicate.
 */
public interface Filter<T extends Expression> {

    /**
     * Helper for type extraction
     */
    Bindings EMPTY_BINDINGS = new Bindings();

    /**
     * @return The class of the predicate this SMAFilter can be applied to.
     */
    Class<T> getPredicateClass();

    /**
     * Translates the given predicate into the corresponding SMA filter.
     *
     * @param store      The event store description.
     * @param expression The predicate to translate.
     * @return The SMA filter for the given predicate.
     */
    Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, T expression);

    /**
     * Translates the given predicate into a ({@link SystemTimeKey}, {@link TID}) cursor obtained by querying available secondary indexes.
     *
     * @param store      The event store description.
     * @param expression The predicate to translate.
     * @return The ({@link SystemTimeKey}, {@link TID}) cursor for the given predicate.
     */
    default Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> translateSI(TABPlusEventStoreComponents store, T expression, Range<Long> timeInterval) throws IOException {
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (!(vars.size() == 1 && consts.size() > 0)) return Optional.empty();

        var v = vars.entrySet().iterator().next();

        try {
            return FilterUtil.getAttribute(v.getValue(), store).flatMap(attr ->
                    getRangeFunction(attr, v, consts).flatMap(rangeFunction ->
                            {
                                try {
                                    return FilterUtil.getSICursor(attr, store, rangeFunction, timeInterval, getFilterPredicate(v, consts));
                                } catch (IOException e) {
                                    throw new WrappingIOException(e);
                                }
                            }
                    )
            );
        } catch (WrappingIOException e) {
            throw e.getCause();
        }
    }

    Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts);

    default Predicate<SecondaryIndexEntry<?>> getFilterPredicate(Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        return x -> true;
    }

    /**
     * Extracts all variables and their index in the argument list
     * of the given expression.
     *
     * @param expression The expression.
     * @return All variables and their index in the argument list
     */
    default Map<Integer, Variable> getVariables(T expression) {
        return getInputs(expression, Variable.class);
    }

    /**
     * Extracts all constants and their index in the argument list
     * of the given expression.
     *
     * @param expression The expression.
     * @return All constants and their index in the argument list
     */
    default Map<Integer, Constant> getConstants(T expression) {
        return getInputs(expression, Constant.class);
    }

    /**
     * Extracts all expressions of the given type and their index in the argument list
     * of the given expression.
     *
     * @param expression The expression.
     * @param clazz      The class of the expressions to extract.
     * @return All expressions of the given type and their index in the argument list
     */
    default <Type> Map<Integer, Type> getInputs(T expression, Class<Type> clazz) {
        Map<Integer, Type> result = new HashMap<>();
        for (int i = 0; i < expression.getArity(); i++) {
            if (clazz.isAssignableFrom(expression.getInput(i).getClass()))
                result.put(i, clazz.cast(expression.getInput(i)));
        }
        return result;
    }

}
