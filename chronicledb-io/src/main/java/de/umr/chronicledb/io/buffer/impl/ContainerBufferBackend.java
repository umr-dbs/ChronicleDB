package de.umr.chronicledb.io.buffer.impl;

import de.umr.chronicledb.io.buffer.impl.base.AbstractContainerBufferBackend;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;

import java.util.function.Function;

/**
 * Non thread-safe implementation of {@link AbstractContainerBufferBackend}.
 */
public final class ContainerBufferBackend<T> extends AbstractContainerBufferBackend<T> {

	public ContainerBufferBackend(Container container, Function<Block, T> deserialize, Function<T, Block> serialize) {
		super(container, deserialize, serialize);
	}
}
