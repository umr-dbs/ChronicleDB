package de.umr.chronicledb.io.container.impl.macroblock.block;

import java.util.List;
import java.util.Optional;

/**
 * 
 */
public final class MBInfo {
	private final List<MBEntryInfo>			entries;
	private final MBPrologInfo	prolog;

	/**
	 * Creates a new MBInfo instance
	 *
	 * @param entries The entries contained in the corresponding MacroBlock
	 */
	public MBInfo(List<MBEntryInfo> entries) {
		this(entries,null);
	}

	/**
	 * Creates a new MBInfo instance
	 *
	 * @param entries The entries contained in the corresponding MacroBlock
	 * @param prolog The prolog of the corresponding MacroBlock
	 */
	public MBInfo(List<MBEntryInfo> entries, MBPrologInfo prolog) {
		this.prolog = prolog;
		this.entries = entries;
	}


	/**
	 * @return the prolog
	 */
	public Optional<MBPrologInfo> getProlog() {
		return Optional.ofNullable(this.prolog);
	}

	/**
	 * @return the entries
	 */
	public List<MBEntryInfo> getEntries() {
		return this.entries;
	}

}
