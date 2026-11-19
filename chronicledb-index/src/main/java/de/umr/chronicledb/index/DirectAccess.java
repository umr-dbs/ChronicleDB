package de.umr.chronicledb.index;

import de.umr.chronicledb.index.data.TID;
import java.io.IOException;
import java.util.Optional;

/**
 * Indexes implementing this interface provide direct access to indexed
 * data via a {@link de.umr.chronicledb.index.data.TID tuple identifier}
 */
public interface DirectAccess<T> {

    /**
     * Retrieves the data element for the given tuple identifier.
     * @param id The tuple identifier
     * @return the data element for the given tuple identifier.
     * @throws IOException In case of an I/O error while loading the corresponding page.
     */
    Optional<T> get( TID id ) throws IOException;
}
