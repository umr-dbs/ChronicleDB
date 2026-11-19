package de.umr.chronicledb.common.util;

import java.lang.ref.Cleaner;

/**
 * Provides a library wide singleton {@link Cleaner} instance.
 */
public final class CleaningUtil {

	private CleaningUtil() {
	}

	private static final Cleaner CLEANER = Cleaner.create();

	/**
	 * @return A cleaner instance.
	 */
	public static Cleaner getCleaner() {
		return CLEANER;
	}

}
