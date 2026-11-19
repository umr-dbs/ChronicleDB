package de.umr.chronicledb.common.util;

import java.util.Objects;

/**
 * A simple immutable key-value pair.
 */
public class KeyValue<Key, Value> {

	private final Key	key;

	private final Value	value;

	/**
	 * Creates a new Pair instance
	 */
	public KeyValue(Key key, Value value) {
		this.key = key;
		this.value = value;
	}

	
	/**
	 * @return the key
	 */
	public Key getKey() {
		return this.key;
	}

	
	/**
	 * @return the value
	 */
	public Value getValue() {
		return this.value;
	}
	

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int hashCode() {
		return Objects.hash(key);
	}


	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean equals(Object obj) {
		if ( this == obj )
			return true;
		if ( obj == null )
			return false;
		if ( getClass() != obj.getClass() )
			return false;
		KeyValue<?,?> other = (KeyValue<?,?>) obj;
		return Objects.equals(key, other.key);
	}


	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return String.format("%s -> %s", this.key, this.value);
	}
	
	

}
