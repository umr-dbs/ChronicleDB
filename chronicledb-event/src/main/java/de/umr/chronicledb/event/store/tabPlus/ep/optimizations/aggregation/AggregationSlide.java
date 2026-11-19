package de.umr.chronicledb.event.store.tabPlus.ep.optimizations.aggregation;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import de.umr.event.Event;

/**
 * This class represents a slide (partial aggregate) used to
 * compose a full window.
 */
public class AggregationSlide {
    /**
     * The aggregation values for this slide.
     */
    private final AggregationValues<SystemTimeEvent> value;

    /**
     * The time interval covered by this slide.
     */
    private final Range<SystemTimeKey> timeInterval;

    /**
     * Creates a new slide instance.
     *
     * @param value        The aggregation values for this slide.
     * @param timeInterval The time interval covered by this slide.
     */
    public AggregationSlide(AggregationValues<SystemTimeEvent> value, Range<SystemTimeKey> timeInterval) {
        this.value = value;
        this.timeInterval = timeInterval;
    }

    /**
     * @return The aggregation values for this slide.
     */
    public AggregationValues<SystemTimeEvent> getValue() {
        return value;
    }

    /**
     * @return The time interval covered by this slide.
     */
    public Range<SystemTimeKey> getTimeInterval() {
        return timeInterval;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return "AggregationSlide{" +
                "value=" + value +
                ", timeInterval=" + timeInterval +
                '}';
    }
}
