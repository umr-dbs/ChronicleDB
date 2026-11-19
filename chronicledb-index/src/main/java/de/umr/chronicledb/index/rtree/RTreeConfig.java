package de.umr.chronicledb.index.rtree;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.chooseSubtree.RTreeChooseSubtree;
import de.umr.chronicledb.index.rtree.overflowTreatment.RTreeOverflowTreatment;
import de.umr.chronicledb.index.rtree.split.RTreeSplit;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.nio.file.Path;
import java.util.function.Function;

@AllArgsConstructor
@Getter
public class RTreeConfig<Value> {

    /** The dimension of the tree */
    private int dimension;

    /** The key function */
    private final Function<Value, NDRectangle> keyFunc;

    /** The function by which the leaf in which to insert a given entry will be found */
    private final RTreeChooseSubtree<Value> chooseSubtree;

    /** The overflow treatment that should be used */
    private final RTreeOverflowTreatment.OverflowTreatments overflowTreatment;

    /** The split algorithm in use */
    private final RTreeSplit<Value> splitter;

    /** The value serializer */
    private final FixedSizeSerializer<Value> valueSerializer;

    /** The tree's storage directory */
    private final Path directory;

    /** The unique name of the index */
    private final String name;

    /** The block factory */
    private final BlockFactory blockFactory;

    /** The block size to use */
    private final int blockSize;

    /** The size of the internal buffer */
    private final int bufferSize;

}
