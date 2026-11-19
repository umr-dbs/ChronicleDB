package de.umr.chronicledb.io.buffer.impl.base;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

import de.umr.chronicledb.io.buffer.BufferBackend;
import de.umr.chronicledb.io.container.Container;
import de.umr.chronicledb.io.raw.Block;

/**
 * {@link BufferBackend} for {@link Container containers}.
 */
public abstract class AbstractContainerBufferBackend<T> implements BufferBackend<Long, T> {

	private final Container container;

	private final Function<Block,T> deserialize;

	private final Function<T,Block> serialize;

	/**
	 *
	 * @param container The container
	 * @param deserialize The deserialization function (Block -> T)
	 * @param serialize The serialization function (T -> Block)
	 */
	public AbstractContainerBufferBackend(Container container, Function<Block, T> deserialize, Function<T, Block> serialize) {
		this.container = container;
		this.deserialize = deserialize;
		this.serialize = serialize;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean contains(Long key) throws IllegalStateException, IOException {
		return container.contains(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean isUpdateable(Long key) throws IllegalStateException, IOException {
		return container.isUpdateable(key);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Optional<T> fetch(Long key) throws IllegalStateException, IOException {
		return container.get(key).map(deserialize);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void update(Long key, T value) throws IllegalStateException, IOException {
		container.update(key, serialize.apply(value));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete(Long key) throws IllegalStateException, IOException {
		container.remove(key);

	}
}
