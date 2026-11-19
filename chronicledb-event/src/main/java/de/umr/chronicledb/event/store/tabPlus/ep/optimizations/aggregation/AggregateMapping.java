package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.EventAggregate;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeCount;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMax;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeMin;
import de.umr.chronicledb.event.store.tabPlus.aggregation.impl.attribute.AttributeSum;
import de.umr.jepc.v2.api.epa.aggregates.*;

import java.util.Optional;


/**
 * This helper class maps aggregate functions defined in JEPC to aggregate functions
 * understood by {@link de.umr.chronicledb.event.store.EventStore event stores}.
 */
public final class AggregateMapping {

    /**
     * Not constructible.
     */
    private AggregateMapping() {
    }

    /**
     * Maps the given JEPC aggregate to its corresponding counterpart.
     *
     * @param in The aggregate function to map.
     * @return The mapped aggregate, or {@link Optional#empty()} if no matching aggregate exists .
     */
    public static Optional<EventAggregate> map(Aggregate in) {
        if (in instanceof Minimum)
            return Optional.of(new AttributeMin(in.getAttributeIn()));
        else if (in instanceof Maximum)
            return Optional.of(new AttributeMax(in.getAttributeIn()));
        else if (in instanceof Count)
            return Optional.of(new AttributeCount(in.getAttributeIn()));
        else if (in instanceof Sum)
            return Optional.of(new AttributeSum(in.getAttributeIn()));

        return Optional.empty();
    }


}
