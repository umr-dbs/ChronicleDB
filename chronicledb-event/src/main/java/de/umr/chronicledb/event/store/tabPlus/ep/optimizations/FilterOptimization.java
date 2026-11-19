package de.umr.chronicledb.event.store.tabPlus.ep.optimizations;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.FilterCursor;
import de.umr.chronicledb.common.query.cursor.impl.InMemorySortedCursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.ep.EPAOptimization;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterRegistry;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.Event;
import de.umr.expressions.definition.Expression;
import de.umr.expressions.definition.bindings.Bindings;
import de.umr.expressions.definition.logical.*;
import de.umr.expressions.translation.ExpressionTranslator;
import de.umr.expressions.translation.TranslatorException;
import de.umr.jepc.v2.api.epa.EPA;
import de.umr.jepc.v2.api.epa.Filter;
import de.umr.jepc.v2.api.epa.Stream;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;

/**
 * This optimization pushes down a filter to the event store.
 * It tries to exploit materialized aggregates and secondary
 * indexes wherever possible.
 */
@MetaInfServices
public class FilterOptimization implements EPAOptimization {

    private static final Logger log = LogManager.getLogger();

    private final FilterRegistry registry = new FilterRegistry();

    /**
     * {@inheritDoc}
     */
    @Override
    public EPA getQualifyingSubGraph() {
        return new Filter(
                new Stream("DUMMY"),
                new True()
        );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Cursor<Event>> maybeProcess(TABPlusEventStoreComponents store, EPA query, Range<Long> timeInterval) throws IOException {
        try {
            Expression condition = ((Filter) query).getCondition();

            var exp = ExpressionTranslator.INSTANCE.translate(
                    condition,
                    Boolean.class,
                    store.getSchema(),
                    new Bindings());

            Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> secondaryIndexFilter = isCompositeCondition(condition) ? Optional.empty() : getTIDCursor(store, condition, timeInterval);

            if ( secondaryIndexFilter.isPresent() ) {
                log.debug("Applying SI-based filter.");

                return Optional.of(
                        new FilterUtil.EventMergeCursor(
                            new FilterCursor<>(
                                    new MapperCursor<>(
                                            new InMemorySortedCursor<>(secondaryIndexFilter.get()),
                                            entry -> {
                                                try {
                                                    return store.getPrimaryIndex().get(entry.getValue()).orElse(null);
                                                } catch (IOException e) {
                                                    throw new WrappingIOException(e);
                                                }
                                            }
                                    ),
                                    event -> event != null && exp.eval(event)
                            ),
                            store.getOutOfOrderStore().filter(SystemTimeKey.mapKeyRangeReverse(timeInterval), exp::eval)
                        )
                );
            }

            var smaPred = getSMAPredicate(store, condition);

            if ( smaPred.isPresent() ) {
                log.debug("Applying SMA-optimization.");
                return Optional.of(store.getStore().filter(timeInterval,exp::eval, smaPred.get()));
            }
            else {
                log.debug("Applying scan-based filter.");
                return Optional.of(store.getStore().filter(timeInterval, exp::eval));
            }
        } catch (TranslatorException te) {
            log.error("Could not translate filter condition.",te);
            return Optional.empty();
        }
    }

    private boolean isCompositeCondition(Expression condition) {
        return condition instanceof And || condition instanceof Or;
    }

    /**
     * Retrieves a ({@link SystemTimeKey}, {@link TID}) cursor by SI based filtering if possible.
     * @param store The event store description.
     * @param condition The original filter condition.
     * @return A pre-filtered ({@link SystemTimeKey}, {@link TID}) cursor if available.
     */
    private Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> getTIDCursor(TABPlusEventStoreComponents store, Expression condition, Range<Long> timeInterval) throws IOException {
        if ( condition instanceof And ) {
            // In case of AND, we add everything we can...
            var res = getTIDCursor(store, condition.getInput(0), timeInterval);
            for ( int i = 1; i < condition.getArity(); i++ ) {
                var next = getTIDCursor(store, condition.getInput(i), timeInterval);
                if ( next.isPresent() ) {
                    res = res.map(p -> (Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>) new FilterUtil.IntersectionCursor<>(p, next.orElseThrow())).or(() -> next);
                }
            }
            return res;
        }
        else if ( condition instanceof Or ) {
            // In case of OR, every branch must be supported
            var res = getTIDCursor(store, condition.getInput(0), timeInterval);
            for ( int i = 1; i < condition.getArity() && res.isPresent(); i++ ) {
                var prev = res.orElseThrow();
                res = getTIDCursor(store, condition.getInput(i), timeInterval).map(p -> new FilterUtil.UnionCursor<>(p, prev));
            }
            return res;
        }
        else if ( condition instanceof Not ) {
            // We cannot simply invert the filtered TIDs
            return Optional.empty();
        }
        else if ( condition instanceof True ) {
            return Optional.empty();
        }
        else if ( condition instanceof False) {
            return Optional.of(Cursor.emptyCursor());
        }
        else {
            // Lookup predicate specific optimizations
            return registry.translateSI(store, condition, timeInterval);
        }
    }

    /**
     * Retrieves a predicate for SMA based filtering if possible.
     * @param store The event store description.
     * @param condition The original filter condition.
     * @return A predicate for SMA based filtering if possible.
     */
    private Optional<Predicate<EventAggregationValues>> getSMAPredicate(TABPlusEventStoreComponents store, Expression condition) {
        if ( condition instanceof And ) {
            // In case of AND, we add everything we can...
            var res = getSMAPredicate(store, condition.getInput(0));
            for ( int i = 1; i < condition.getArity(); i++ ) {
                var next = getSMAPredicate(store, condition.getInput(i));
                if ( next.isPresent() ) {
                    res = res.map(p -> p.and(next.orElseThrow())).or(() -> next);
                }
            }
            return res;
        }
        else if ( condition instanceof Or ) {
            // In case of OR, every branch must be supported
            var res = getSMAPredicate(store, condition.getInput(0));
            for ( int i = 1; i < condition.getArity() && res.isPresent(); i++ ) {
                var prev = res.orElseThrow();
                res = getSMAPredicate(store, condition.getInput(i)).map(p -> p.or(prev));
            }
            return res;
        }
        else if ( condition instanceof Not ) {
            // We cannot simply negate the sma predicate
            return Optional.empty();
        }
        else if ( condition instanceof True ) {
            return Optional.of(x -> true);
        }
        else if ( condition instanceof False) {
            return Optional.of(x -> false);
        }
        else {
            // Lookup predicate specific optimizations
            return registry.translateSMA(store, condition);
        }
    }
}
