package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.index.data.TID;
import de.umr.expressions.definition.Expression;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.Predicate;

/**
 * This class manages all available implementations of the {@link Filter} interface.
 * The {@link de.umr.chronicledb.event.store.tabPlus.ep.optimizations.FilterOptimization}
 * uses this registry to lookup optimizations for specific predicates.
 * The matching is done by comparing a predicate's class to the result of the
 * {@link Filter#getPredicateClass()} method.
 */
public class FilterRegistry {

    /**
     * The logger
     */
    private static final Logger log = LogManager.getLogger();

    /**
     * The registry
     */
    private final Map<Class<? extends Expression>, Filter<Expression>> registry = new HashMap<>();


    /**
     * Creates a new instance.
     */
    public FilterRegistry() {
        log.info("Initializing Filter registry.");
        ServiceLoader<Filter> sl = ServiceLoader.load(Filter.class);

        for (var f : sl) {
            log.info("Adding implementation for predicate: {}", f.getPredicateClass().getName());
            registry.put(f.getPredicateClass(), f);
        }
    }

    /**
     * Looks up the optimization for the given expression and returns
     * the corresponding SMA filter.
     *
     * @param store The event store description.
     * @param expr  The expression to lookup.
     * @return The SMA filter for the given expression.
     */
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, Expression expr) {
        return Optional.ofNullable(registry.get(expr.getClass()))
                .flatMap(f -> f.translateSMA(store, expr));
    }

    /**
     * Looks up the optimization for the given expression and returns
     * the corresponding ({@link SystemTimeKey}, {@link TID}) cursor.
     *
     * @param store The event store description.
     * @param expr  The expression to lookup.
     * @return The ({@link SystemTimeKey}, {@link TID}) cursor for the given expression.
     */
    public Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> translateSI(TABPlusEventStoreComponents store, Expression expr, Range<Long> timeInterval) throws IOException {
        try {
            return Optional.ofNullable(registry.get(expr.getClass()))
                    .flatMap(f -> {
                        try {
                            return f.translateSI(store, expr, timeInterval);
                        } catch (IOException e) {
                            throw new WrappingIOException(e);
                        }
                    });
        } catch (WrappingIOException e) {
            throw e.getCause();
        }
    }
}
