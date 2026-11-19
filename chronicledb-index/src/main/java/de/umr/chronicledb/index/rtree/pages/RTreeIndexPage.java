package de.umr.chronicledb.index.rtree.pages;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeEntry;
import de.umr.chronicledb.index.rtree.pages.entry.RTreeIndexEntry;

import java.util.*;
import java.util.stream.Collectors;

public class RTreeIndexPage<Value> extends RTreePage<Value> implements Iterable<KeyValue<NDRectangle, Long>> {

    private final Collection<RTreeIndexEntry<Value>> values = new ArrayList<>();

    /**
     * Find the entry that has to expand the least to accommodate the given rectangle
     * @param geo the rectangle
     * @return the id of the page that has to expand the least
     */
    public Long findEntryMinimalExpand(NDRectangle geo) {
        double minimumExpand = Double.MAX_VALUE;
        Long toInsertId = null;
        for (KeyValue<NDRectangle, Long> entry : this) {
            double potentialAreaExpand = entry.getKey().getPotentialAreaExpand(geo);
            if (potentialAreaExpand <= minimumExpand) {
                toInsertId = entry.getValue();
                minimumExpand = potentialAreaExpand;
            }
        }
        return toInsertId;
    }

    /**
     * Find the entry so that the overlap between all entries has to increase the least to accommodate for the given geometry
     * @param geo the given geometry
     * @return The ID of the page of the resulting entry that has been found
     */
    public Long findEntryMinimalOverlapExpand(NDRectangle geo) {
        double minimumExpand = Double.POSITIVE_INFINITY;
        Long toInsertId = getValues().iterator().next().getValue();
        double potentialAreaExpand = 0; // only to resolve ties later
        List<NDRectangle> allRectangles = getValues().stream().map(KeyValue::getKey).collect(Collectors.toCollection(LinkedList::new));
        for (KeyValue<NDRectangle, Long> entry : this) {
            var expandedEntry = entry.getKey().copy();
            expandedEntry.reshapeRectangle(geo);

            // calculate potential overlap expand
            double potentialOverlapExpand = 0;
            for (var other : allRectangles) {
                if (entry.getKey() != other) {
                    potentialOverlapExpand += expandedEntry.getOverlap(other);
                    potentialOverlapExpand -= entry.getKey().getOverlap(other);
                }
            }

            // check for a new potential best entry
            if (potentialOverlapExpand < minimumExpand) {
                minimumExpand = potentialOverlapExpand;
                toInsertId = entry.getValue();
                potentialAreaExpand = entry.getKey().getPotentialAreaExpand(geo);
            } else if (potentialOverlapExpand == minimumExpand) {
                // if overlap area is equal, compare the area enlargement
                if (entry.getKey().getPotentialAreaExpand(geo) < potentialAreaExpand) {
                    minimumExpand = potentialOverlapExpand;
                    toInsertId = entry.getValue();
                    potentialAreaExpand = entry.getKey().getPotentialAreaExpand(geo);
                }
            }
        }
        return toInsertId;
    }

    /**
     * Returns a copy of all entries as a KeyValue Pair
     * @return A copy of the values
     */
    public Collection<KeyValue<NDRectangle, Long>> getValues() {
        return values.stream().map(x -> new KeyValue<>(x.getRectangle(), x.getId())).collect(Collectors.toList());
    }

    /**
     * Inserts the given ID with the given rectangle
     * @param id is the ID that should be inserted
     * @param rectangle is the corresponding rectangle to the ID
     */
    public void insert(Long id, NDRectangle rectangle) {
        if(this.getRectangle() == null)
            setRectangle(rectangle.copy());
        values.add(new RTreeIndexEntry<>(rectangle.copy(), id));
        this.rectangle.reshapeRectangle(rectangle);
    }

    /**
     * Sets the rec of the given ID to the given rec
     * @param id is the ID from which the rec has to be updated
     * @param rec is the rec that will be set
     * @return <code>true</code> if the rec of this page changed through the update
     */
    public boolean updateEntry(Long id, NDRectangle rec) {
        var check = values.removeIf(x -> x.getId().equals(id));
        if (check) {
            values.add(new RTreeIndexEntry<>(rec, id));
            var iter = iterator();
            rectangle = iter.next().getKey().copy();
            while (iter.hasNext()) {
                rectangle.reshapeRectangle(iter.next().getKey().copy());
            }
        }
        return true;
    }

    public Optional<NDRectangle> getEntryRectangle(Long id) {
        for (var x : values) {
            if (x.getId().equals(id)) {
                return Optional.of(x.getRectangle());
            }
        }
        return Optional.empty();
    }

    @Override
    public Collection<RTreeEntry<Value>> getEntries() {
        return new ArrayList<>(values);
    }

    @Override
    public void clear() {
        values.clear();
        rectangle = null;
    }

    @Override
    public boolean isLeaf() {
        return false;
    }

    @Override
    public int getEntryCount() {
        return values.size();
    }

    @Override
    public Iterator<KeyValue<NDRectangle, Long>> iterator() {
        return getValues().iterator();
    }

    @Override
    public boolean underflows(RTreePageLimits<Value> pl) {
        return pl.getMinIndexEntries() > values.size();
    }

    @Override
    public boolean overflows(RTreePageLimits<Value> pl) {
        return pl.getMaxIndexEntries() < values.size();
    }

    public boolean deleteEntry(Long id){
        return values.removeIf(x -> x.getId().equals(id));
    }

    public boolean deleteEntrySingle(NDRectangle rec){
        RTreeIndexEntry<Value> toRemove = null;
        for (RTreeEntry<Value> next : values) {
            if (next.asIndexEntry().getRectangle().compareTo(rec) == 0) {
                toRemove = next.asIndexEntry();
                break;
            }
        }
        return toRemove != null && values.remove(toRemove);
    }
}
