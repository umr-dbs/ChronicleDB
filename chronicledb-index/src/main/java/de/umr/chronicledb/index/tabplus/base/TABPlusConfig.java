package de.umr.chronicledb.index.tabplus.base;

import java.nio.file.Path;

import de.umr.chronicledb.index.IndexModificationCallback;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.io.raw.BlockFactory;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Configuration of a {@link AbstractTABPlusTree}.
 * 
 * @param <Key>
 *            The key type.
 * @param <Value>
 *            The value type.
 */
@AllArgsConstructor
@Getter
public class TABPlusConfig<Key extends Comparable<Key>, Value> {

	/** The description of indexed values */
	private final TABPlusIndexValueDescription<Key, Value>	valueDescription;

	/** The tree's storage directory */
	private final Path										directory;

	/** The unique name of the index */
	private final String									name;

	/** The block factory */
	private final BlockFactory								blockFactory;

	/** The block size to use */
	private final int										blockSize;

	/** The size of the internal buffer */
	private final int										bufferSize;

	/** The spare space to reserve within tree nodes */
	private final float										spare;
}
