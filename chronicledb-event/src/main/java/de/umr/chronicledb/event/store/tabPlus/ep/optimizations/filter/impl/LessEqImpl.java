package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.FilterUtil;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.LessEq;
import org.kohsuke.MetaInfServices;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Filter implementation for the {@link LessEq} predicate.
 * It uses min and/or max aggregates of numeric values to create
 * an SMA filter, depending on which side of the comparison the variable is.
 */
@MetaInfServices(Filter.class)
public class LessEqImpl extends NumericComparisonImpl<LessEq> {

    public LessEqImpl() {
        super(LessEq.class);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected AttributeAggregate getAggregate(String attributeName, boolean variableOnLeft) {
        return variableOnLeft ? new AttributeMin(attributeName) : new AttributeMax(attributeName);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean interpretComparisonVariableOnLeft(int cmpVal) {
        return cmpVal <= 0;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean interpretComparisonVariableOnRight(int cmpVal) {
        return cmpVal > 0;
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        if (v.getKey() == 0) {
            return Optional.of(si -> {
                final var value = (Comparable<?>) consts.get(1).getValue();
                return FilterUtil.createRange(
                        attr.getType(),
                        FilterUtil.getMin(attr, si),
                        value,
                        true,
                        true
                );
            });
        } else {
            return Optional.of(si -> {
                final var value = (Comparable<?>) consts.get(1).getValue();
                return FilterUtil.createRange(
                        attr.getType(),
                        value,
                        FilterUtil.getMax(attr, si),
                        true,
                        true
                );
            });
        }
    }
}