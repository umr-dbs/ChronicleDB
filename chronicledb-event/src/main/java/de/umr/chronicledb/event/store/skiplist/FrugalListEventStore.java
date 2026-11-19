package de.umr.chronicledb.event.store.skiplist;

import de.umr.chronicledb.event.store.event.SystemTimeEvent;
import de.umr.chronicledb.event.store.event.SystemTimeKey;
import de.umr.chronicledb.event.store.secondaryIndex.SecondaryIndex;
import de.umr.chronicledb.event.store.skiplist.base.AbstractFrugalListEventStore;
import de.umr.chronicledb.event.store.snapshot.SystemTimeSequenceProvider;
import de.umr.chronicledb.index.skiplist.base.AbstractFrugalSkipList;
import de.umr.event.schema.Attribute;
import de.umr.event.schema.EventSchema;

import java.io.IOException;
import java.util.Map;

/**
 * Implementation of the {@link AbstractFrugalListEventStore} for single-threaded
 * environments. In other words, this implementation is not thread-safe.
 */
public final class FrugalListEventStore extends AbstractFrugalListEventStore {

    /**
     * Creates a new AbstractFrugalListEventStore.
     *
     * @param streamName                 The name of the stream.
     * @param factory                    The factory for creating the primary index ({@link AbstractFrugalSkipList}).
     * @param secondaryIndexes           The secondary indexes.
     * @param schema                     The event schema.
     * @param systemTimeSequenceProvider The global SystemTime sequence provider.
     * @throws IOException On any error creating the primary index.
     */
    public FrugalListEventStore(String streamName, SkipListFactory<? extends AbstractFrugalSkipList<SystemTimeKey, SystemTimeEvent>> factory, Map<Attribute, ? extends SecondaryIndex<?>> secondaryIndexes, EventSchema schema, SystemTimeSequenceProvider systemTimeSequenceProvider) throws IOException {
        super(streamName, factory, secondaryIndexes, schema, systemTimeSequenceProvider);
    }
}