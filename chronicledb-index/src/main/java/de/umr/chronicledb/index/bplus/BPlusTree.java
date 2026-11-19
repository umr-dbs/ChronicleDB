package de.umr.chronicledb.index.bplus;

import de.umr.chronicledb.index.bplus.base.AbstractBPlusTree;
import de.umr.chronicledb.index.storage.ContainerStorageConfig;

import java.io.IOException;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;

/**
 * Implementation of a B+-Tree.
 *
 * @param <Key>   The key type, used to access the entries
 * @param <Value> The value type
 */
public class BPlusTree<Key extends Comparable<Key>, Value> extends AbstractBPlusTree<Key,Value> {

    public BPlusTree(BPlusConfig<Key, Value> config, ContainerStorageConfig storageConfig) throws IOException {
        // We use a No-Lock in this case
        super(config, storageConfig, new Lock() {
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
                return new Condition() {
                    @Override
                    public void await() throws InterruptedException {
                    }

                    @Override
                    public void awaitUninterruptibly() {
                    }

                    @Override
                    public long awaitNanos(long nanosTimeout) throws InterruptedException {
                        return 0;
                    }

                    @Override
                    public boolean await(long time, TimeUnit unit) throws InterruptedException {
                        return false;
                    }

                    @Override
                    public boolean awaitUntil(Date deadline) throws InterruptedException {
                        return false;
                    }

                    @Override
                    public void signal() {
                    }

                    @Override
                    public void signalAll() {
                    }
                };
            }
        });
    }
}
