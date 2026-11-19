package de.umr.chronicledb.index.bplus;

import de.umr.chronicledb.index.IndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.nio.file.Path;

@AllArgsConstructor
@Getter
public class BPlusConfig<Key extends Comparable<Key>, Value> {

    /** The description of indexed values */
    private final BPlusIndexValueDescription<Key, Value> valueDescription;

    /** The tree's storage directory */
    private final Path directory;

    /** The unique name of the index */
    private final String name;

    /** The block factory */
    private final BlockFactory blockFactory;

    /** The block size to use */
    private final int										blockSize;

    /** The size of the internal buffer */
    private final int										bufferSize;

}
