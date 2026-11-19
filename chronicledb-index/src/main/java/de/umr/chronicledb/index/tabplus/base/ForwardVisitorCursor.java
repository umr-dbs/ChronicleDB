package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexForwardVisitor;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;

import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

/**
 * A generic cursor for traversing an {@link AbstractTABPlusTree}. Please
 * see the {@link TreeIndexVisitor} interface for details.
 * @param <Key> The key type of the corresponding tree.
 * @param <Value> The value type of the corresponding tree.
 * @param <Result> The result type of the applied visitor.
 */
public final class ForwardVisitorCursor<Key extends Comparable<Key>, Value, Result> extends AbstractCursor<Result> {



    private final TABPlusIndexValueDescription<Key,Value> vd;
    private final AbstractQueryScope<Key,Value> scope;
    private final TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Key,Value>,Key,Value,Result> v;
    private final Mutable<Result> next = new Mutable<>();
    private TreeIndexForwardVisitor.Navigate lastResult;

    private AbstractTABPlusTree.TABPlusIndexEntry<Key,Value> prevEntry;
    private Buffer.ReadOnly<Long,TABPlusPage<Key,Value>> page;
    private Iterator<?> entries;

    public ForwardVisitorCursor(TABPlusIndexValueDescription<Key, Value> vd, AbstractQueryScope<Key, Value> scope, TreeIndexForwardVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Key, Value>, Key, Value, Result> v) {
        this.vd = vd;
        this.scope = scope;
        this.v = v;
    }

    @Override
    protected Optional<Result> doOpen() throws IOException {
        page = scope.getRootReadOnly();
        lastResult = initPage(scope.getSnapshot().getKeyRange().getLower(), TreeIndexForwardVisitor.Navigate.DOWN);
        return next.isEmpty() ? computeNext() : Optional.of(next.get());
    }

    private TreeIndexForwardVisitor.Navigate initPage(Key lower, TreeIndexForwardVisitor.Navigate move) {
        if ( page.getValue().isIndex() ) {
            entries = page.getValue().asIndex().iterateEntries(vd);
            if ( !entries.hasNext() )
                return v.illegalMove(move,next);

            var ie = (IndexEntry<Key,Value>) entries.next();
            var range = new Range<>(lower, ie.getKey(), true, true);
            prevEntry = new AbstractTABPlusTree.TABPlusIndexEntry<>(ie.getChildId(), range, ie.getAggregates());
            return v.visitIndexEntry(
                    move,
                    prevEntry,
                    next);
        }
        else {
            entries = page.getValue().asLeaf().iterateEntries();
            if ( !entries.hasNext() ) {
                return v.illegalMove(move, next);
            }
            v.enterLeaf(new Range<>(lower, page.getValue().asLeaf().getMaxKey(vd).orElseThrow(), true, true));
            return v.visitElement(move, (Value) entries.next(), next);
        }
    }


    @Override
    protected void doClose() {
        page.close();
    }

    @Override
    protected Optional<Result> computeNext() throws IOException {
        next.reset();
        while ( next.isEmpty() && lastResult != TreeIndexForwardVisitor.Navigate.TERMINATE ) {
            switch (lastResult) {
                case NEXT:
                    lastResult = handleNext();
                    break;
                case DOWN: {
                    lastResult = handleDown();
                    break;
                }
            }
        }
        return Optional.ofNullable(next.get());
    }

    private TreeIndexForwardVisitor.Navigate handleNext() throws IOException {
        if ( entries.hasNext() ) {
            Object element = entries.next();
            if ( element instanceof IndexEntry ) {
                var ie = (IndexEntry<Key,Value>) element;
                var range = new Range<>(prevEntry.getKeyRange().getUpper(), ie.getKey(), true, true);
                prevEntry = new AbstractTABPlusTree.TABPlusIndexEntry<>(ie.getChildId(), range, ie.getAggregates());
                return v.visitIndexEntry(
                        TreeIndexForwardVisitor.Navigate.NEXT,
                        prevEntry,
                        next);
            }
            else {
                return v.visitElement(TreeIndexForwardVisitor.Navigate.NEXT, (Value) element, next);
            }
        }
        else if ( page.getValue().getNext().isPresent() ) {
            // Latch coupling
            var tmp = scope.getReadOnly(page.getValue().getNext().orElseThrow()).orElseThrow();
            page.close();
            page = tmp;
            return initPage(prevEntry.getKeyRange().getUpper(), TreeIndexForwardVisitor.Navigate.NEXT);
        }
        else {
            return v.illegalMove(TreeIndexForwardVisitor.Navigate.NEXT, next);
        }
    }

    private TreeIndexForwardVisitor.Navigate handleDown() throws IOException {
        if ( page.getValue().isLeaf() )
            return v.illegalMove(TreeIndexForwardVisitor.Navigate.DOWN, next);

        // Latch coupling
        var tmp = scope.getReadOnly(prevEntry.getPageId()).orElseThrow();
        page.close();
        page = tmp;
        return initPage(prevEntry.getKeyRange().getLower(), TreeIndexForwardVisitor.Navigate.DOWN);
    }
}
