package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;


import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregate;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.Expression;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Base class for all SMAFilters for binary numeric comparisons.
 *
 * @param <T> The actual expression type.
 */
public abstract class NumericComparisonImpl<T extends Expression> implements Filter<T> {

    /**
     * The actual expression class
     */
    private final Class<T> clazz;

    /**
     * Creates a new instance.
     *
     * @param clazz The class of the acutal expression.
     */
    NumericComparisonImpl(Class<T> clazz) {
        this.clazz = clazz;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Class<T> getPredicateClass() {
        return clazz;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public final Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, T expression) {
        var available = store.getAggregationOptimizer().getAvailableAggregates();
        var vars = getVariables(expression);
        var consts = getConstants(expression);

        if (vars.isEmpty() || consts.isEmpty())
            return Optional.empty();

        Optional<Predicate<EventAggregationValues>> result = Optional.empty();
        var v = vars.entrySet().iterator().next();
        var c = consts.entrySet().iterator().next();
        Attribute.DataType vt = v.getValue().getDataType(store.getSchema(), EMPTY_BINDINGS);

        if (!vt.isNumeric())
            return Optional.empty();

        AttributeAggregate agg = getAggregate(v.getValue().getName(), v.getKey() < c.getKey());
        Predicate<Integer> interpret = (v.getKey() < c.getKey())
                ? this::interpretComparisonVariableOnLeft
                : this::interpretComparisonVariableOnRight;

        if (available.contains(agg)) {
            if (vt.isIntegral()) {
                var cv = ((Number) c.getValue().getValue()).longValue();
                result = Optional.of(eav -> eav.getAggregationValue(agg, Number.class)
                        .map(x -> interpret.test(Long.compare(x.longValue(), cv)))
                        .orElse(true));
            } else {
                var cv = ((Number) c.getValue().getValue()).doubleValue();
                result = Optional.of(eav -> eav.getAggregationValue(agg, Number.class)
                        .map(x -> interpret.test(Double.compare(x.doubleValue(), cv)))
                        .orElse(true));
            }

        }
        return result;
    }

    /**
     * @param attributeName  The name of the attribute
     * @param variableOnLeft Indicator whether the variable is placed on the left side of the comparison.
     * @return The SMA to use.
     */
    protected abstract AttributeAggregate getAggregate(String attributeName, boolean variableOnLeft);

    /**
     * Interprets the comparison of the constant with the value from the specified
     * aggregate ({@link #getAggregate(String, boolean)}), in cases the variable
     * occurs on the left side of the comparison.
     *
     * @param cmpVal The result of the compare operation.
     * @return <code>true</code> if the data summarized by the aggregate is relevant for the filter, <code>false</code> otherwise.
     */
    protected abstract boolean interpretComparisonVariableOnLeft(int cmpVal);

    /**
     * Interprets the comparison of the constant with the value from the specified
     * aggregate ({@link #getAggregate(String, boolean)}), in cases the variable
     * occurs on the right side of the comparison.
     *
     * @param cmpVal The result of the compare operation.
     * @return <code>true</code> if the data summarized by the aggregate is relevant for the filter, <code>false</code> otherwise.
     */
    protected abstract boolean interpretComparisonVariableOnRight(int cmpVal);

}
