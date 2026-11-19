package de.umr.chronicledb.io.container.impl.macroblock.block;

/**
 * Describes the result of a modification (insert, update entry) of a
 * {@link MacroBlock}.
 */
public enum MBModResult {
	/** Data was successfully stored */
	SUCCESS,
	/** No enough space to store the data */
	INSUFFICIENT_SPACE,
	/** Data was partially stored. Further action is required. */
	PARTIAL
}