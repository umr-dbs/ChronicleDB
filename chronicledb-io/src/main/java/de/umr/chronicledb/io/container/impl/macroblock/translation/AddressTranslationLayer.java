package de.umr.chronicledb.io.container.impl.macroblock.translation;

import java.io.IOException;
import java.util.Iterator;
import java.util.OptionalLong;

import de.umr.chronicledb.io.container.impl.macroblock.AbstractMacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.raw.RawBlockIO;

/**
 * Translation layer for the {@link AbstractMacroBlockContainer}. This
 * translation maps logical entry ids to the corresponding {@link MacroBlock}
 * id.
 */
public interface AddressTranslationLayer {

	/**
	 * @return A new entry id.
	 */
	long reserveEntryId();

	/**
	 * Checks if the given id is mapped to a MacroBlock.
	 * 
	 * @param entryId
	 *            The id to check
	 * @return <code>true> if the given id is mapped to a MacroBlock, <code>false</code>
	 *         otherwise.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative).
	 * @throws IOException
	 *             On any I/O error during execution.
	 */
	boolean contains(long entryId) throws IllegalArgumentException, IOException;

	/**
	 * Retrieves the MacroBlock id for the given entry id.
	 * 
	 * @param entryId
	 *            The entry id.
	 * @return The MacroBlock id for the given entry id.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative).
	 * @throws IOException
	 *             On any I/O error during execution.
	 */
	OptionalLong getTranslation(long entryId) throws IllegalArgumentException, IOException;

	/**
	 * Checks if the mapping for the given ID may be updated (i.e., if it was
	 * previously reserved and not yet deleted).
	 * 
	 * @param entryId
	 *            The entry id.
	 * @return <code>true> if the mapping for given id may be updated, <code>false</code>
	 *         otherwise.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative).
	 * @throws IOException
	 *             On any I/O error during execution.
	 */
	boolean isUpdateable(long entryId) throws IllegalArgumentException, IOException;

	/**
	 * Updates the translation for the given entryId.
	 * 
	 * @param entryId
	 *            The entryId to change.
	 * @param macroBlockId
	 *            The new MacroBlock id.
	 * @return
	 * 				The old translation value, if any.
	 *
	 * @throws IllegalArgumentException
	 *             If either of the given ids is invalid (i.e., negative), or
	 *             the mapping was deleted previously.
	 * @throws IOException
	 *             On any I/O error during execution.
	 */
	OptionalLong updateTranslation(long entryId, long macroBlockId) throws IllegalArgumentException, IOException;

	/**
	 * Removes the translation for the given entryId.
	 * 
	 * @param entryId
	 *            The entryId to remove.
	 * @return
     * 				The old translation value.
	 * @throws IllegalArgumentException
	 *             If either of the given ids is invalid (i.e., negative), or
	 *             the mapping was deleted previously.
	 * @throws IOException
	 *             On any I/O error during execution.
	 */
	long removeTranslation(long entryId) throws IllegalArgumentException, IOException;

	/**
	 * Closes this {@link AddressTranslationLayer} possibly appending state
	 * information to the given I/O layer.
	 * 
	 * @param io
	 *            The I/O layer.
	 */
	void close(RawBlockIO io) throws IOException;

	/**
	 * @return All ids with a valid mapping in ascending order.
	 * @throws IOException
	 *             On any I/O error.
	 */
	Iterator<Long> getIds() throws IOException;

}
