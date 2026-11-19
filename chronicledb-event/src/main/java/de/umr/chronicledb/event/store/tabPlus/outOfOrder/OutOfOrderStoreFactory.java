package de.umr.chronicledb.event.store.tabPlus.outOfOrder;

import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.base.AbstractTABPlusTree;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Factory for creating an {@link OutOfOrderStore} to be used within an {@link AbstractTABPlusTree}
 */
public interface OutOfOrderStoreFactory {
	
	/**
	 * Creates the store for the given parameters.
	 * @param directory The storage directory of the corresponding {@link AbstractTABPlusTree}
	 * @param name The name of the corresponding {@link AbstractTABPlusTree}
	 * @param description The description of the stored values.
	 * @return An {@link OutOfOrderStore} for the given parameters.
	 * @throws IOException On any I/O error creating the store.
	 */
	<Key extends Comparable<Key>, Value> OutOfOrderStore<Key, Value> create( Path directory, String name, TABPlusIndexValueDescription<Key, Value> description) throws IOException;

}
