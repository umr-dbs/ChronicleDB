package de.umr.chronicledb.io.concurrent.buffer.impl;

import de.umr.chronicledb.io.buffer.impl.base.AbstractContainerBufferBackend;
import de.umr.chronicledb.io.concurrent.buffer.ConcurrentBufferBackend;
import de.umr.chronicledb.io.concurrent.container.ConcurrentContainer;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;

import java.util.function.Function;

/**
 * {@link ConcurrentBufferBackend} for {@link ConcurrentContainer
 * ConcurrentContainers}
 */
public final class ConcurrentContainerBufferBackend<T> extends AbstractContainerBufferBackend<T>
	implements ConcurrentBufferBackend<Long, T> {

	public ConcurrentContainerBufferBackend(ConcurrentContainer container, Function<Block, T> deserialize, Function<T, Block> serialize) {
		super(container, deserialize, serialize);
	}
}
