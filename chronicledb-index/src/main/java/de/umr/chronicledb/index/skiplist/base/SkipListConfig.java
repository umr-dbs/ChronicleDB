package de.umr.chronicledb.index.skiplist.base;

import de.umr.chronicledb.index.skiplist.SkipListIndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.nio.file.Path;

@AllArgsConstructor
@Getter
public class SkipListConfig<Key extends Comparable<Key>, Value> {

    /** The description of values */
    private final SkipListIndexValueDescription<Key,Value> valueDescription;

    /** The skiplist's storage directory */
    private final Path directory;

    /** The unique name of the index */
    private final String									name;

    //todo Naidile
    //this has to be filename and not name of index

    /** The block factory */
    private final BlockFactory blockFactory;

    /** The block size to use */
    private final int										blockSize;

    /** The size of the internal buffer */
    private final int										bufferSize;

    /** The spare space to reserve within tree nodes */
    private final float										spare;
}
