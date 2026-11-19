package de.umr.chronicledb.event.store.event;

import de.umr.chronicledb.event.store.EventStore;
import de.umr.event.Event;

/**
 * This class represents an event including its system time.
 * That is the time it arrived at the {@link EventStore}
 */
public interface SystemTimeEvent extends Event {

    /**
     * @return The system time of this event.
     */
    long getSystemTime();
}
