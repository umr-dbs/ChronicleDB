package de.umr.chronicledb.index.tabplus.pages;

import de.umr.chronicledb.common.query.cursor.impl.PeekableCursor;
import de.umr.chronicledb.common.serialization.FixedSizeSerializer;
import de.umr.chronicledb.common.serialization.Serializer;
import de.umr.chronicledb.common.util.KeyValue;
import de.umr.chronicledb.index.tabplus.base.TABPlusConfig;

import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Function;

public class MergeUtil {

    public static <Key extends Comparable<Key>,Value> KeyValue<List<LeafPage<Key,Value>>, List<List<Integer>>> mergeLeaf(LeafPage<Key,Value> leaf, PeekableCursor<KeyValue<Key,Value>> elements, TABPlusConfig<Key, Value> config) {
        final List<LeafPage<Key,Value>> result = new ArrayList<>();
        final List<List<Integer>> oldIndexes = new ArrayList<>();
        final Function<Value,Key> keyFunc = config.getValueDescription().getKeyFunc();
        final Optional<Key> maxKey = leaf.getMaxKey(config.getValueDescription());
        final Serializer<Value> serializer = config.getValueDescription().getValueSerializer();
        List<LeafPage.CacheEntry<Value>> src = leaf.cache;
        // Copy the serialized data
        ByteBuffer srcBytes = ByteBuffer.allocate(leaf.bytes.capacity())
                .put(leaf.bytes.duplicate().flip())
                .flip().position(TABPlusPage.OFFSET_DATA_START);

        final int lastEnd = srcBytes.limit();

        // We perform updates in-place
        LeafPage<Key,Value> current = leaf;
        List<Integer> oldLeafIndex = new ArrayList<>();
        leaf.cache = new ArrayList<>(src.size());
        leaf.bytes.position(TABPlusPage.OFFSET_DATA_START);
        int srcIdx = 0;

        // This is ugly
        while ( elements.hasNext() && maxKey.map( mk -> elements.peek().getKey().compareTo(mk) <= 0 ).orElse(true ) ) {
            final Key nextKey  = elements.peek().getKey();

            // Copy all entries with smaller key from original page
            // Loop through the entries, and batch them for copy
            int srcEndOffset = srcBytes.position();
            int dstOffset = current.bytes.position();
            for ( ; srcIdx < src.size() && keyFunc.apply(src.get(srcIdx).getValue()).compareTo(nextKey)  <= 0; srcIdx++ ) {
                int tmpEndOffset = (srcIdx == src.size() - 1) ? lastEnd : src.get(srcIdx + 1).getOffset();
                int cpySize = tmpEndOffset - srcBytes.position();
                // Leaf overflows -> roll-over
                if (cpySize > current.bytes.remaining()) {
                    // Copy bytes so far
                    if ( srcEndOffset > srcBytes.position() )
                        current.bytes.put(srcBytes.limit(srcEndOffset));

                    final TABPlusPage.SplitResult<Key, Value> split = current.split(config);
                    final int sizeAfterSplit = current.getEntryCount();
                    result.add(current);
                    oldIndexes.add(new ArrayList<>(oldLeafIndex.subList(0, sizeAfterSplit)));
                    current = split.getNewPage().asLeaf();
                    oldLeafIndex = new ArrayList<>(oldLeafIndex.subList(sizeAfterSplit, oldLeafIndex.size()));
                    dstOffset = current.bytes.position();
                }
                current.cache.add(new LeafPage.CacheEntry<>(dstOffset,src.get(srcIdx).getValue()));
                oldLeafIndex.add(srcIdx);
                dstOffset += (tmpEndOffset-srcEndOffset);
                srcEndOffset = tmpEndOffset;
            }

            if ( srcEndOffset > srcBytes.position() )
                current.bytes.put(srcBytes.limit(srcEndOffset));

            // Write merge entry
            int newEntryOffset = current.bytes.position();
            try {
                serializer.serialize(elements.peek().getValue(), current.bytes);
                current.cache.add(new LeafPage.CacheEntry<>(newEntryOffset, elements.next().getValue()));
                oldLeafIndex.add(-1);
            }
            catch ( BufferOverflowException oe ) {
                current.bytes.position(newEntryOffset);
                final TABPlusPage.SplitResult<Key, Value> split = current.split(config);
                final int sizeAfterSplit = current.getEntryCount();
                result.add(current);
                oldIndexes.add(new ArrayList<>(oldLeafIndex.subList(0, sizeAfterSplit)));
                current = split.getNewPage().asLeaf();
                oldLeafIndex = new ArrayList<>(oldLeafIndex.subList(sizeAfterSplit, oldLeafIndex.size()));
            }
        }

        // Copy trailing elements from original page
        int srcEndOffset = srcBytes.position();
        int dstOffset = current.bytes.position();
        for ( ; srcIdx < src.size(); srcIdx++ ) {
            int tmpEndOffset = (srcIdx == src.size() - 1) ? lastEnd : src.get(srcIdx + 1).getOffset();
            int size = tmpEndOffset - srcBytes.position();
            // Roll-Over
            if (size > current.bytes.remaining()) {
                if ( srcEndOffset > srcBytes.position() )
                    current.bytes.put(srcBytes.limit(srcEndOffset));

                final TABPlusPage.SplitResult<Key, Value> split = current.split(config);
                final int sizeAfterSplit = current.getEntryCount();
                result.add(current);
                oldIndexes.add(new ArrayList<>(oldLeafIndex.subList(0, sizeAfterSplit)));
                current = split.getNewPage().asLeaf();
                oldLeafIndex = new ArrayList<>(oldLeafIndex.subList(sizeAfterSplit, oldLeafIndex.size()));
                dstOffset = current.bytes.position();
            }
            current.cache.add(new LeafPage.CacheEntry<>(dstOffset,src.get(srcIdx).getValue()));
            oldLeafIndex.add(srcIdx);
            dstOffset += (tmpEndOffset-srcEndOffset);
            srcEndOffset = tmpEndOffset;
        }

        if ( srcEndOffset > srcBytes.position() )
            current.bytes.put(srcBytes.limit(srcEndOffset));

        result.add(current);
        oldIndexes.add(oldLeafIndex);
        return new KeyValue<>(result, oldIndexes);
    }




    public static <Key extends Comparable<Key>,Value> List<IndexPage<Key,Value>> mergeIndex(IndexPage<Key,Value> index, Iterator<IndexEntry<Key,Value>> elements, int mergeStartIndex, TABPlusConfig<Key,Value> config) {

        FixedSizeSerializer<IndexEntry<Key,Value>> serializer = config.getValueDescription().getIndexEntrySerializer();
        List<IndexPage<Key,Value>> result = new ArrayList<>();

        IndexPage<Key,Value> current = index;
        index.cache.subList(mergeStartIndex, index.cache.size()).clear();
        index.bytes.position(TABPlusPage.OFFSET_DATA_START + (serializer.getSerializedSize() * mergeStartIndex));
        index.bytes.limit(index.bytes.capacity());

        while ( elements.hasNext() ) {
            // Roll over
            if (current.bytes.remaining() < serializer.getSerializedSize()) {
                current.setEntryCount(current.cache.size());
                final TABPlusPage.SplitResult<Key, Value> split = current.split(config);
                result.add(current);
                current = split.getNewPage().asIndex();
            }

            IndexEntry<Key, Value> nextEntry = elements.next();

            serializer.serialize(nextEntry, current.bytes);
            current.cache.add(nextEntry);
        }

        current.setEntryCount(current.cache.size());
        result.add(current);
        return result;
    }
}
