package de.umr.chronicledb.event.store.secondaryIndex;

import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.index.OrderedIndex;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Predicate;

public interface SecondaryIndex<K extends Comparable<K>> extends OrderedIndex<K, SecondaryIndexEntry<K>> {

    /**
     * Replaces the first entry stored in this index which fulfills the given predicate with the new entry.
     * The intended use of this method is to only update the {@link de.umr.chronicledb.index.data.TID} of a
     * {@link SecondaryIndexEntry} already stored in this index. Because of this, implementors of this method
     * can assume the serialized size of the new entry will be equal to the size of the old entry.
     * @param newEntry The new entry to replace the existing entry.
     * @param pred The predicate for identifying the entry to be replaced.
     * @throws IOException
     */
    void updateEntry(SecondaryIndexEntry<K> newEntry, Predicate<SecondaryIndexEntry<K>> pred) throws IOException;

    /**
     * Tries to estimate the selectivity of the given range.
     * @param queryKeyRange The range for which the selectivity should be estimated
     * @return An optional containing the estimated selectivity if it was possible to estimate it
     */
    default Optional<Double> estimateSelectivity(Range<K> queryKeyRange) {
        final Optional<Range<K>> keyRange = getKeyRange();
        if (!keyRange.isPresent() || keyRange.get().isDisjointTo(queryKeyRange)) return Optional.of(0.);
        if (queryKeyRange.getLower() instanceof Number) {
            final Range<? extends Number> indexKeyRange = (Range<? extends Number>) keyRange.get();
            if (indexKeyRange.getUpper().doubleValue() == (indexKeyRange.getLower().doubleValue())) return Optional.of(1.);
            queryKeyRange = keyRange.get().intersection(queryKeyRange);
            return Optional.of((((Number) queryKeyRange.getUpper()).doubleValue() - ((Number) queryKeyRange.getLower()).doubleValue()) / (indexKeyRange.getUpper().doubleValue() - indexKeyRange.getLower().doubleValue()));
        }
        return Optional.empty();
    }
}
