package de.umr.chronicledb.index.rtree;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.index.rtree.base.AbstractRTree;
import de.umr.chronicledb.index.rtree.chooseSubtree.RStarRevisedChooseSubtree;
import de.umr.chronicledb.index.rtree.chooseSubtree.RStarTreeChooseSubtree;
import de.umr.chronicledb.index.rtree.chooseSubtree.RTreeChooseSubtree;
import de.umr.chronicledb.index.rtree.chooseSubtree.RTreeGuttmanChooseSubtree;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangle;
import de.umr.chronicledb.index.rtree.ndgeometry.NDRectangleSerializer;
import de.umr.chronicledb.index.rtree.overflowTreatment.RTreeNormalOverflowTreatment;
import de.umr.chronicledb.index.rtree.overflowTreatment.RTreeOverflowTreatment;
import de.umr.chronicledb.index.rtree.split.*;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;
import de.umr.chronicledb.index.storage.MainMemoryContainerStorageConfig;
import de.umr.chronicledb.io.raw.impl.PseudoBlockFactory;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

/**
 * Convenience subclass of {@link AbstractRTree} that uses purely in-memory
 * storage (no disk I/O, no Block serialization overhead).
 *
 * @param <Value> The value type stored in the tree.
 */
public class MainMemoryRTree<Value> extends AbstractRTree<Value> {

    public enum SplitStrategy {
        LINEAR,
        QUADRATIC,
        EXPONENTIAL,
        RSTARREVISED,
        RSTAR,
        GREENE
    }

    public enum OverflowStrategy {
        NORMAL,
        RSTAR
    }

    public enum SubtreeStrategy{
        NORMAL,
        RSTARREVISED,
        RSTAR,
    }


    private MainMemoryRTree(RTreeConfig<Value> config, Lock rootLock) throws IOException {
        super(config, new MainMemoryContainerStorageConfig(), rootLock);
    }

    private MainMemoryRTree(RTreeConfig<Value> config) throws IOException {
        this(config, new Lock() {
            @Override
            public void lock() {

            }

            @Override
            public void lockInterruptibly() throws InterruptedException {

            }

            @Override
            public boolean tryLock() {
                return false;
            }

            @Override
            public boolean tryLock(long time, TimeUnit unit) throws InterruptedException {
                return false;
            }

            @Override
            public void unlock() {

            }

            @Override
            public Condition newCondition() {
                return null;
            }
        });
    }

    public static <T> MainMemoryRTree<T> createTree(
            int entriesPerPage,
            int dimension,
            Function<T, NDRectangle> keyFunc,
            RTreeSplit<T> split,
            RTreeChooseSubtree<T> chooseSubtree,
            RTreeOverflowTreatment.OverflowTreatments overflowTreatment) throws IOException {
        int serializedSize = new NDRectangleSerializer(dimension).getSerializedSize();
        int blockSize = entriesPerPage * serializedSize;
        blockSize += split instanceof RStarRevisedSplit ?
                dimension * Double.BYTES : 0;
        RTreeConfig<T> config = new RTreeConfig<>(
                dimension,
                keyFunc,
                chooseSubtree,
                overflowTreatment,
                split,
                new FixedSizeSerializer<T>() {
                    @Override
                    public int getSerializedSize() {
                        return serializedSize;
                    }

                    @Override
                    public void serialize(T value, ByteBuffer target) throws BufferOverflowException {

                    }

                    @Override
                    public T deserialize(ByteBuffer src) throws BufferUnderflowException {
                        return null;
                    }
                },
                null,
                "Ignore",
                new PseudoBlockFactory(),
                blockSize,
                Integer.MAX_VALUE);
        return new MainMemoryRTree<>(config);
    }

    @Override
    public void close() throws IOException {

    }
}
