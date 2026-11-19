package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.data.TID;

import java.io.Closeable;
import java.io.IOException;
import java.util.*;

public interface OutOfOrderMerger<Key extends Comparable<Key>, Value> extends Closeable {

    class Result<Key extends Comparable<Key>,Value> {
        private final Key minMergedKey;
        private final Key maxMergedKey;
        private final List<FlankEntry<Key,Value>> flank;
        private final Iterator<KeyValue<Key,Value>> remaining;

        public Result(Key minMergedKey, Key maxMergedKey, List<FlankEntry<Key, Value>> flank, Iterator<KeyValue<Key,Value>> remaining) {
            this.minMergedKey = minMergedKey;
            this.maxMergedKey = maxMergedKey;
            this.flank = flank;
            this.remaining = remaining;
        }

        public Key getMinMergedKey() {
            return minMergedKey;
        }

        public Key getMaxMergedKey() {
            return maxMergedKey;
        }

        public List<FlankEntry<Key, Value>> getFlank() {
            return flank;
        }

        public Iterator<KeyValue<Key, Value>> getRemaining() {
            return remaining;
        }
    }



    class FlightRecorder<Value> {

        private class DestSrc {
            final Value v;
            TID from;

            public DestSrc(Value v) {
                this.v = v;
            }

            public DestSrc(Value v, TID from) {
                this.v = v;
                this.from = from;
            }

            public Optional<TID> getFrom() {
                return Optional.ofNullable(from);
            }
        }

        private class DestSrcList  {
            final List<DestSrc> items = new ArrayList<>();

            public DestSrcList(DestSrc elm) {
                items.add(elm);
            }

            DestSrcList add(DestSrc elm) {
                items.add(elm);
                return this;
            }

            boolean isEmpty() {
                return items.isEmpty();
            }

            Optional<DestSrc> remove(Value v) {
                for ( var li = items.listIterator(); li.hasNext(); ) {
                    DestSrc ds = li.next();
                    // We found it
                    // TODO: What with duplicates?
                    if ( ds.v.equals(v) ) {
                        li.remove();
                        return Optional.of(ds);
                    }
                }
                return Optional.empty();
            }
        }


        SortedMap<TID, DestSrcList> dests = new TreeMap<>(Comparator.reverseOrder());

        public void inserted(Value v, TID dest) {
            var item = new DestSrc(v);
            dests.compute(dest, (k,list) -> list == null ? new DestSrcList(item) : list.add(item) );
        }

        public void moved(Value v, TID oldDest, TID newDest) {
            if ( oldDest.equals(newDest) )
                return;

            var list = dests.get(oldDest);
            // Never seen in this cycle
            if ( list == null ) {
                var item = new DestSrc(v,oldDest);
                dests.compute(newDest, (k,l) -> l == null ? new DestSrcList(item) : l.add(item) );
            }
            // Something was mapped to the old id already
            else {
                var candidate = list.remove(v);

                // Remove empty lists
                if ( list.isEmpty() )
                    dests.remove(oldDest);

                // This value was not re-mapped yet
                if ( !candidate.isPresent() ) {
                    var item = new DestSrc(v,oldDest);
                    dests.compute(newDest, (k,l) -> l == null ? new DestSrcList(item) : l.add(item) );
                }
                // A newly inserted value is moved -- Simply re-insert with new TID
                else if ( !candidate.get().getFrom().isPresent() ) {
                    inserted(v,newDest);
                }
                // Mapped to original position -> remove
                else if ( candidate.get().getFrom().map(newDest::equals).orElse(false) ) {
                    // Nothing to do
                }
                // This is a re-re-mapping
                else {
                    var item = new DestSrc(v,candidate.get().getFrom().get());
                    dests.compute(newDest, (k,l) -> l == null ? new DestSrcList(item) : l.add(item) );
                }
            }
        }

        public void apply(IndexModificationCallback<Value> callback) {
            for ( var e : dests.entrySet() ) {
                if ( e.getValue().items.size() > 1 )
                    throw new IllegalStateException("Two mappings point to the same destination.");

                for ( DestSrc ds : e.getValue().items ) {
                    if ( ds.getFrom().isPresent() ) {
                        callback.moved(ds.v,ds.from,e.getKey());
                    }
                    else {
                        callback.inserted(ds.v,e.getKey());
                    }
                }
            }
            dests.clear();
        }
    }


    Result<Key, Value> merge(Iterator<Value> entries) throws IOException;
}
