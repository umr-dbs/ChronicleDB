package de.umr.chronicledb.index.tabplus;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.Objects;

import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.util.KeyValue;

/**
 * 
 */
public class TABPlusTestUtil {

	public static class Square {

		public final long	value;
		public final long	squareValue;

		/**
		 * Creates a new Square instance
		 * 
		 * @param value
		 */
		public Square(long value) {
			this.value = value;
			this.squareValue = value * value;
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public int hashCode() {
			return Objects.hash(squareValue, value);
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public boolean equals(Object obj) {
			if ( this == obj )
				return true;
			if ( obj == null )
				return false;
			if ( getClass() != obj.getClass() )
				return false;
			Square other = (Square) obj;
			return this.squareValue == other.squareValue && this.value == other.value;
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public String toString() {
			return String.format("%d*%d=%d", this.value, this.value, this.squareValue);
		}
	}

	@SuppressWarnings("JavadocReference")
	public static class SquareWNull extends Square {

		public final Long nullable;

		/**
		 * Creates a new Square instance
		 * 
		 * @param value
		 * @param squareValue
		 */
		public SquareWNull(long value, boolean setNull) {
			super(value);
			this.nullable = setNull ? null : Long.valueOf(value);
		}
	}

	public static class SquareSerializer implements FixedSizeSerializer<Square> {

		/**
		 * @{inheritDoc}
		 */
		@Override
		public void serialize(Square value, ByteBuffer target) throws BufferOverflowException {
			target.putLong(value.value).putLong(value.squareValue);
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public Square deserialize(ByteBuffer src) throws BufferUnderflowException {
			Square result = new Square(src.getLong());
			src.getLong();
			return result;
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public int getSerializedSize() {
			return 2 * Long.BYTES;
		}
	}

	public static class SquareWNullSerializer implements FixedSizeSerializer<SquareWNull> {

		/**
		 * @{inheritDoc}
		 */
		@Override
		public void serialize(SquareWNull value, ByteBuffer target) throws BufferOverflowException {
			target.putLong(value.value).putLong(value.squareValue);
			if ( value.nullable == null ) {
				target.put((byte) 1).putLong(Long.MIN_VALUE);
			}
			else {
				target.put((byte) 0).putLong(value.nullable);
			}
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public SquareWNull deserialize(ByteBuffer src) throws BufferUnderflowException {
			long v = src.getLong();
			src.getLong();
			boolean isNull = src.get() != 0;
			src.getLong();
			return new SquareWNull(v, isNull);
		}

		/**
		 * @{inheritDoc}
		 */
		@Override
		public int getSerializedSize() {
			return 3 * Long.BYTES + Byte.BYTES;
		}

	}

	public static class Pair {
		private final long a, b;

		@Override
		public boolean equals(Object o) {
			if (this == o) return true;
			if (o == null || getClass() != o.getClass()) return false;
			Pair pair = (Pair) o;
			return a == pair.a &&
					b == pair.b;
		}

		@Override
		public int hashCode() {
			return Objects.hash(a, b);
		}

		public Pair(long a, long b) {
			this.a = a;
			this.b = b;
		}

		public long getA() {
			return a;
		}

		public long getB() {
			return b;
		}
	}

	public static class PairSerializer implements FixedSizeSerializer<Pair> {

		@Override
		public int getSerializedSize() {
			return 2 * Long.BYTES;
		}

		@Override
		public void serialize(Pair value, ByteBuffer target) throws BufferOverflowException {
			target.putLong(value.getA()).putLong(value.getB());
		}

		@Override
		public Pair deserialize(ByteBuffer src) throws BufferUnderflowException {
			return new Pair(src.getLong(), src.getLong());
		}
	}

}
