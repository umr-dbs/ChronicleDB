package de.umr.chronicledb.index;

import de.umr.chronicledb.index.data.TID;

/**
 * Callback interface for notifications on inserts.
 */
public interface IndexModificationCallback<Value> {

	/**
	 * This method returns a callback-instance that discards all notifications
	 * about inserts and updates.
	 * 
	 * @param <Value, Key>
	 * @return
	 */
	static <Value> IndexModificationCallback<Value> noopCallback() {
		return new IndexModificationCallback<>() {

			/**
			 * @{inheritDoc}
			 */
			@Override
			public void inserted(Value value, TID id) {
			}

			/**
			 * @{inheritDoc}
			 */
			@Override
			public void moved(Value value, TID idOld, TID idNew) {
			}

		};
	}

	/**
	 * Invoked by the underlying index upon insertion of a value.
	 *
	 * @param value
	 *            The inserted value.
	 * @param id
	 *            The tuple id of the inserted value.
	 */
	void inserted(Value value, TID id);

	/**
	 * Invoked by the underlying index upon changes of the tuple id.
	 * 
	 * @param value
	 *            The moved value.
	 * @param idOld
	 *            The old tuple id.
	 * @param idNew
	 *            The new tuple id.
	 */
	void moved(Value value, TID idOld, TID idNew);

}
