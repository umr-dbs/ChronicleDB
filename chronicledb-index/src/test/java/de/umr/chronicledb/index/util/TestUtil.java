package de.umr.chronicledb.index.util;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 
 */
public final class TestUtil {

	private TestUtil() {
	}

	public static final Path TEST_ROOT_DIR =
		Paths.get(System.getProperty("user.home"), "chronicle-next-tests", "index");
}
