package de.umr.chronicledb.io.container.impl.macroblock.translation.impl;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import de.umr.chronicledb.common.util.WrappingIOException;
import de.umr.chronicledb.io.container.impl.MacroBlockContainer;
import de.umr.chronicledb.io.container.impl.macroblock.block.MBEntryInfo;
import de.umr.chronicledb.io.container.impl.macroblock.block.MacroBlock;
import de.umr.chronicledb.io.container.impl.macroblock.translation.AddressTranslationLayer;
import de.umr.chronicledb.io.raw.Block;
import de.umr.chronicledb.io.raw.BlockFactory;
import de.umr.chronicledb.io.raw.RawBlockIO;

/**
 * Translation layer for the {@link MacroBlockContainer}. This implementation is
 * pure main memory based. That is, for opening an existing container, the whole
 * mapping needs to be rebuilt. This implementation is thread-safe.
 */
public final class InMemoryAddressTranslation implements AddressTranslationLayer {

	private static final long	UNMAPPED_ID		= Long.MIN_VALUE;

	private final Set<Long>		reserved		=
		ConcurrentHashMap.newKeySet(Runtime.getRuntime().availableProcessors() * 2);

	private final List<Long>	translations	= new ArrayList<>();

	public static InMemoryAddressTranslation load(RawBlockIO io, BlockFactory bf) throws IOException {
		try {
			InMemoryAddressTranslation result = new InMemoryAddressTranslation();
			RecoveryIterator allEntries = new RecoveryIterator(io, bf);
			while (allEntries.hasNext()) {
				final AddressTranslationEntry t = allEntries.next();

				if ( t.getEntryId() > Integer.MAX_VALUE )
					throw new IllegalStateException("Maximum number of entries exceeded.");

				int entryId = (int) t.getEntryId();

				// Fill with unmapped values
				while (result.translations.size() <= entryId) {
					result.translations.add(UNMAPPED_ID);
				}
				result.translations.set(entryId, t.getMacroBlockId());
			}
			return result;
		}
		catch (WrappingIOException wio) {
			throw wio.getCause();
		}
	}

	/**
	 * Creates a new and empty InMemoryAddressTranslation instance.
	 */
	private InMemoryAddressTranslation() {
	}

	/**
	 * @return A new entry id.
	 */
	public long reserveEntryId() {
		long result;
		synchronized (translations) {
			translations.add(UNMAPPED_ID);
			result = translations.size() - 1;
		}
		reserved.add(result);
		return result;
	}

	/**
	 * Checks if the given id is mapped to a MacroBlock.
	 * 
	 * @param entryId
	 *            The id to check
	 * @return <code>true> if the given id is mapped to a MacroBlock, <code>false</code>
	 *         otherwise.
	 * @throws IllegalArgumentException
	 *             If the given id is invalid (i.e., negative).
	 */
	public boolean contains(long entryId) {
		if ( entryId < 0 )
			throw new IllegalArgumentException(String.format("Contains failed. Invalid entry id: %d.", entryId));

		return entryId < translations.size() && translations.get((int) entryId) != UNMAPPED_ID;
	}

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
	 */
	public boolean isUpdateable(long entryId) {
		if ( entryId < 0 )
			throw new IllegalArgumentException(String.format("IsUpdateable failed. Invalid entry id: %d.", entryId));
		return entryId < translations.size() &&
			(translations.get((int) entryId) != UNMAPPED_ID || reserved.contains(entryId));
	}

	/**
	 * Updates the translation for the given entryId.
	 * 
	 * @param entryId
	 *            The entryId to change.
	 * @param macroBlockId
	 *            The new MacroBlock id.
	 * @throws IllegalArgumentException
	 *             If either of the given ids is invalid (i.e., negative), or
	 *             the mapping was deleted previously.
	 */
	public OptionalLong updateTranslation(long entryId, long macroBlockId) {
		if ( !isUpdateable(entryId) )
			throw new IllegalArgumentException(
					String.format("UpdateTranslation failed. No entry for id: %d.", entryId));
		else if ( macroBlockId < 0 )
			throw new IllegalArgumentException(
					String.format("UpdateTranslation failed. Invalid MacroBlock id: %d.", macroBlockId));
		long oldId = translations.set((int) entryId, macroBlockId);
		reserved.remove(entryId);
		return oldId == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(oldId);
	}

	/**
	 * Removes the translation for the given entryId.
	 * 
	 * @param entryId
	 *            The entryId to change.
	 * @throws IllegalArgumentException
	 *             If either of the given ids is invalid (i.e., negative), or
	 *             the mapping was deleted previously.
	 */
	public long removeTranslation(long entryId) {
		if ( entryId < 0 || entryId >= translations.size() )
			throw new IllegalArgumentException(String.format("RemoveTranslation failed. Invalid entry id: %d.", entryId));

		long old = translations.set((int) entryId, UNMAPPED_ID);

		if ( old == UNMAPPED_ID )
			throw new IllegalArgumentException(
					String.format("RemoveTranslation failed. No entry for id: %d.", entryId));
		return old;
	}

	/**
	 * Retrieves the MacroBlock id for the given entry id.
	 * 
	 * @param entryId
	 *            The entry id.
	 * @return The MacroBlock id for the given entry id.
	 */
	public OptionalLong getTranslation(long entryId) {
		if ( entryId < 0 )
			throw new IllegalArgumentException(String.format("GetTranslation failed. Invalid entry id: %d.", entryId));
		else if ( entryId >= translations.size() )
			return OptionalLong.empty();

		long result = translations.get((int) entryId);
		return result == UNMAPPED_ID ? OptionalLong.empty() : OptionalLong.of(result);

	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void close(RawBlockIO io) {
		// Nothing to do
	}

	/* 
	 * 
	 * INNER CLASSES
	 * 
	 */

	private static class RecoveryIterator implements Iterator<AddressTranslationEntry> {

		private final RawBlockIO		io;
		private final Block				block;
		private long					currentMBId		= -1L;
		private Iterator<MBEntryInfo>	currentMBInfo	= Collections.emptyIterator();

		private AddressTranslationEntry	next;

		private RecoveryIterator(RawBlockIO io, BlockFactory f) throws IOException {
			this.io = io;
			this.block = f.create(io.getBlockSize());
			this.next = computeNext();
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public boolean hasNext() {
			return next != null;
		}

		/**
		 * {@inheritDoc}
		 */
		@Override
		public AddressTranslationEntry next() {
			AddressTranslationEntry result = next;
			try {
				next = computeNext();
			}
			catch (IOException ex) {
				throw new WrappingIOException(ex);
			}
			return result;
		}

		private AddressTranslationEntry computeNext() throws IOException {
			while (!currentMBInfo.hasNext() && currentMBId < io.getNumberOfBlocks() - 1) {
				currentMBId++;
				io.readBlock(currentMBId, block);
				currentMBInfo = MacroBlock.load(block.getSize(), block).getInfo().getEntries().iterator();
			}
			return currentMBInfo.hasNext() ? new AddressTranslationEntry(currentMBInfo.next().getId(),
				currentMBId) : null;
		}
	}

	static class AddressTranslationEntry {

		private final long	entryId;
		private final long	macroBlockId;

		/**
		 * Creates a new AddressTranslation instance
		 * 
		 * @param entryId
		 *            The id of the entry
		 * @param macroBlockId
		 *            The corresponding MacroBlock id.
		 * @throws IllegalArgumentException
		 *             If any of the given ids is invalid (i.e. negative)
		 */
		public AddressTranslationEntry(long entryId, long macroBlockId) {
			if ( entryId < 0 )
				throw new IllegalArgumentException(String.format("Invalid entry id: %d.", entryId));
			else if ( macroBlockId < 0 )
				throw new IllegalArgumentException(String.format("Invalid MacroBlock id: %d.", entryId));

			this.entryId = entryId;
			this.macroBlockId = macroBlockId;
		}

		/**
		 * @return the entryId
		 */
		public long getEntryId() {
			return this.entryId;
		}

		/**
		 * @return the macroBlockId
		 */
		public long getMacroBlockId() {
			return this.macroBlockId;
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Iterator<Long> getIds() {

		return new Iterator<>() {

			private int nextId = -1;
			private Integer next = computeNext();

			/**
			 * {@inheritDoc}
			 */
			@Override
			public boolean hasNext() {
				return next != null;
			}

			/**
			 * {@inheritDoc}
			 */
			@Override
			public Long next() {
				Long result = (next == null) ? null : next.longValue();
				next = computeNext();
				return result;
			}

			private Integer computeNext() {
				for (nextId++; nextId < translations.size(); nextId++) {
					if (translations.get(nextId) != UNMAPPED_ID)
						return nextId;
				}
				return null;
			}
		};
	}
}
