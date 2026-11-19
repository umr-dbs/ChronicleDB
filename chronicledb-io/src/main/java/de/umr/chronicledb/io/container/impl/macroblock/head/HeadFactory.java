package de.umr.chronicledb.io.container.impl.macroblock.head;

import java.io.IOException;

import de.umr.chronicledb.io.buffer.Buffer.Managed;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;

public interface HeadFactory {

	interface HeadBackend {

		/**
		 * Flushes the {@link MacroBlock} with the given key from buffer to
		 * persistent storage.
		 * 
		 * @param key
		 *            The key of the {@link MacroBlock} to flush..
		 */
		void flushEntry(Long key) throws IOException;

		/**
		 * @return A fresh {@link MacroBlock} to be used for append operations.
		 */
		Managed<Long, MacroBlock> nextBlock() throws IOException;
	}

	/**
	 * Creates a new {@link Head} instance.
	 * 
	 * @param current
	 *            The current {@link MacroBlock} used for appends.
	 * @param hb
	 *            The backend to use.
	 * @return A new {@link Head} instance.
	 */
	Head create(Managed<Long, MacroBlock> current, HeadBackend hb);
}