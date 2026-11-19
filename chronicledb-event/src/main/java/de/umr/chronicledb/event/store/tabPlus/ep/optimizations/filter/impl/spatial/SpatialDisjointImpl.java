package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.impl.spatial;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.tabPlus.aggregation.EventAggregationValues;
import de.umr.chronicledb.event.store.tabPlus.ep.TABPlusEventStoreComponents;
import de.umr.chronicledb.event.store.tabPlus.ep.optimizations.filter.Filter;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.event.schema.Attribute;
import de.umr.expressions.definition.atomic.Constant;
import de.umr.expressions.definition.atomic.Variable;
import de.umr.expressions.definition.predicate.Unequal;
import de.umr.expressions.definition.predicate.spatial.SpatialDisjoint;
import org.kohsuke.MetaInfServices;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Filter implementation for inequality predicate ({@link Unequal}).
 * For this predicate no filtering is possible.
 */
@MetaInfServices(Filter.class)
public class SpatialDisjointImpl implements Filter<SpatialDisjoint> {

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<SpatialDisjoint> getPredicateClass() {
        return SpatialDisjoint.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Predicate<EventAggregationValues>> translateSMA(TABPlusEventStoreComponents store, SpatialDisjoint expression) {
        return Optional.empty();
    }

    @Override
    public Optional<Function<SecondaryIndex<?>, Range<?>>> getRangeFunction(Attribute attr, Map.Entry<Integer, Variable> v, Map<Integer, Constant> consts) {
        return Optional.empty();
    }
}
