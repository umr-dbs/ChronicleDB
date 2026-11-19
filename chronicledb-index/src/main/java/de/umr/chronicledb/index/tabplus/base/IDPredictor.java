package de.umr.chronicledb.index.tabplus.base;

import java.util.List;

import de.umr.chronicledb.index.tabplus.TABPlusTree;
import de.umr.chronicledb.index.tabplus.pages.IndexPage;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;

/**
 * The {@link TABPlusTree} predicts the physical id's of pages. This way sibling
 * linking can set and previously written nodes do not need to be touched if
 * their next neighbor is written to disk. This class implements the prediction
 * of ids.
 * 
 * @param <Key>
 *            The index key type.
 * @param <Value>
 *            The index value type.
 */
public final class IDPredictor<Key extends Comparable<Key>, Value> {

	/** The index configuration */
	private final TABPlusConfig<Key, Value>	config;

	/**
	 * Shourtcut, stores the number of index entries within an inner node
	 * assuming the configured spare space
	 */
	private final int						indexEntriesPerNode;

	/**
	 * Creates a new IDPredictor instance
	 * 
	 * @param config
	 *            The index configuration
	 */
	public IDPredictor(TABPlusConfig<Key, Value> config) {
		this.config = config;
		this.indexEntriesPerNode = TABPlusPage.getIndexEntryCount(config.getBlockSize(), config.getSpare(),
			config.getValueDescription());
	}

	/**
	 * Predicts the id for the given index page. Thereby this method assumes
	 * that the next index entry added will have the given nextChildId.
	 * 
	 * @param page
	 *            The page to predict the id for.
	 * @param nextChildId
	 *            The (predicted) id of the next index entry that is added to
	 *            the given page.
	 * @return The predicted id of the given index page.
	 */
	public long predictId(IndexPage<Key, Value> page, long nextChildId) {
		long remainingEntries = page.getEntriesLeft(config.getValueDescription()) - 1;
		assert remainingEntries >= 0;
		return remainingEntries * getIdsPerLevel(page.getLevel() - 1) + nextChildId + 1;
	}

	/**
	 * Calculates how many ids are covered by one index entry of the given
	 * level. Thereby this method assumes a spare space as configured in the
	 * index configuration.
	 * 
	 * @param level
	 *            The leve to calculate.
	 * @return The number of ids that are covered by one index entry of the
	 *         given level.
	 */
	private long getIdsPerLevel(int level) {
		long result = 1L;
		for (int i = 1; i <= level; i++) {
			result += (long) Math.pow(indexEntriesPerNode, i);
		}
		return result;
	}

	/**
	 * @return The predicted id for the first leaf of a tree
	 */
	public long predictFirstLeafId() {
		return 0L;
	}

	/**
	 * Predicts the next id based on the given id and tree-level.
	 * 
	 * @param currentId
	 *            The id of the last persisted node of the given level.
	 * @param level
	 *            The tree-level to predict the id for.
	 * @param rightFlank
	 *            The right flank of the tree.
	 * @return The predicted next id for the given level.
	 */
	public long predictNextId(long currentId, int level, List<FlankEntry<Key, Value>> rightFlank) {
		long additional = 1;
		for (int i = 0; i < level; i++) {
			additional += (long) Math.pow(indexEntriesPerNode, i + 1);
		}
		for (int i = level + 1; i < rightFlank.size() &&
			rightFlank.get(i).getPage().asIndex().getEntriesLeft(config.getValueDescription()) == 1; i++) {
			additional++;
		}
		return currentId + additional;
	}

}
