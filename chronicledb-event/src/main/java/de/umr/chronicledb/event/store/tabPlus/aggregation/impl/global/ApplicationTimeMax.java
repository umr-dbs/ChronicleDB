package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

/**
 * Computes the maximum value over the application time.
 */
public class ApplicationTimeMax extends GlobalAggregate{
    /**
     * Creates a new ApplicationTimeMax instance
     */
    public ApplicationTimeMax() {
        super(ApplicationTimeMaxProvider.ID);
    }
}
