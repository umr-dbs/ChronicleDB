package de.umr.chronicledb.index.skiplist.pages;


import lombok.Getter;

@Getter
public class PageEntry<Key extends Comparable<Key>, Value> {

    private final long predictedId;
    private final SkipListPage<Key, Value> page;

    public PageEntry(long predictedId, SkipListPage<Key, Value> page) {
        this.predictedId = predictedId;
        this.page = page;
    }

}