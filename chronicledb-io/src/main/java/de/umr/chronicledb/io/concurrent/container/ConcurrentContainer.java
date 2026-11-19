package de.umr.chronicledb.io.concurrent.container;

import de.umr.chronicledb.io.container.Container;

/**
 * This is a marker interface for {@link Container containers} supporting
 * concurrent access (i.e., thread-safe containers).
 */
public interface ConcurrentContainer extends Container {

}
