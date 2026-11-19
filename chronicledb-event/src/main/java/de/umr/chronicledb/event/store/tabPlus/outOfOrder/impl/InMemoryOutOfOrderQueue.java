package de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl;

import de.umr.chronicledb.common.query.aggregation.Aggregate;
import de.umr.chronicledb.common.query.cursor.Cursor;
import de.umr.chronicledb.common.query.cursor.impl.MapperCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.OutOfOrderStore;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.AbstractInMemoryOutOfOrderQueue;
import de.umr.chronicledb.event.store.tabPlus.outOfOrder.impl.base.ElementOffsetPair;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.aggregation.AggregationValues;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * In-memory out-of-order store implementation. This implementation uses a
 * sorted set to store data in ascending key-order. In order to match the query
 * semantics, each of the query methods duplicates the query-relevant data.
 */
public final class InMemoryOutOfOrderQueue<Key extends Comparable<Key>, Value> extends AbstractInMemoryOutOfOrderQueue<Key,Value> {

	/**
	 * Creates a new ImMemoryOutOfOrderQueue instance
	 */
	public InMemoryOutOfOrderQueue(TABPlusIndexValueDescription<Key, Value> valueDesc, int maxSize) {
		super(valueDesc,maxSize, TreeSet::new);
	}

}
