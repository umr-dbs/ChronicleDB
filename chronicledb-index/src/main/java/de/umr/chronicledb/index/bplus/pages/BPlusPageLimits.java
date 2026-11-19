package de.umr.chronicledb.index.bplus.pages;

import de.umr.chronicledb.io.buffer.Buffer;
import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class BPlusPageLimits<Key extends Comparable<Key>,Value> {

    private final int minIndexEntries;
    private final int maxIndexEntries;

    private final int minLeafEntries;
    private final int maxLeafEntries;

}
