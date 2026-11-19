package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.index.data.TID;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.Greater;
import de.umr.expressions.definition.predicate.Less;
import de.umr.expressions.definition.predicate.Unequal;
import org.kohsuke.MetaInfServices;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Filter implementation for inequality predicate ({@link Unequal}).
 * For this predicate no SMA-based filtering is possible.
 */
@MetaInfServices(Filter.class)
public class UnequalImpl implements Filter<Unequal> {

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<Unequal> getPredicateClass() {
        return Unequal.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, Unequal expression) {
        return Optional.empty();
    }

    @Override
    public Optional<Cursor<FilterUtil.ComparableKeyValue<SystemTimeKey, TID>>> translateSI(TABPlusEventStoreComponents store, Unequal expression, Range<Long> timeInterval) throws IOException {
        final var a = expression.getInput(0);
        final var b = expression.getInput(1);
        try {
            return new LessImpl().translateSI(store, new Less(a, b), timeInterval).map(c ->
                    {
                        try {
                            return new FilterUtil.UnionCursor<>(
                                    c,
                                    new GreaterImpl().translateSI(store, new Greater(a, b), timeInterval).orElseThrow()
                            );
                        } catch (IOException e) {
                            throw new WrappingIOException(e);
                        }
                    }
            );
        } catch (WrappingIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        return Optional.empty();
    }
}
