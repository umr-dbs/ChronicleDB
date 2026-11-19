package de.umr.chronicledb.io.raw;

import java.nio.ByteBuffer;

/**
 * Represents a block of data with a fixed size.
 */
public interface Block {

	/**
	 * @return The size of this block in bytes
	 */
	int getSize();

	/**
	 * @return The byte buffer representing the content of this block
	 */
	ByteBuffer getBytes();

}
