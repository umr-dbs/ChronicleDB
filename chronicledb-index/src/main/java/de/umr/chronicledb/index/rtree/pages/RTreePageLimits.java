package de.umr.chronicledb.index.rtree.pages;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class RTreePageLimits<Value> {

    private final int minIndexEntries;
    private final int maxIndexEntries;

    private final int minLeafEntries;
    private final int maxLeafEntries;

}
