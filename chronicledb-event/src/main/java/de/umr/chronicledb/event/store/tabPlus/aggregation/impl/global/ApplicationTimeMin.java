package de.umr.chronicledb.event.store.tabPlus.aggregation.impl.global;

/**
 * Computes the minimum value over the application time.
 */
public class ApplicationTimeMin extends GlobalAggregate {

    /**
     * Creates a new ApplicationTimeMin instance
     */
    public ApplicationTimeMin() {
        super(ApplicationTimeMinProvider.ID);
    }
}
