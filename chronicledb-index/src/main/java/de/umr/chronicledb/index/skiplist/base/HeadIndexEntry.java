package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.index.data.TID;
import de.umr.chronicledb.index.skiplist.pages.CacheEntry;
import lombok.Getter;
import lombok.Setter;

@Getter
public class HeadIndexEntry<Value> {

    private final TID tid;
    private final CacheEntry<Value> entry;
    @Setter
    private short level;

    public HeadIndexEntry(TID tid, CacheEntry<Value> entry, short level) {
        this.tid = tid;
        this.entry = entry;
        this.level = level;
    }

}