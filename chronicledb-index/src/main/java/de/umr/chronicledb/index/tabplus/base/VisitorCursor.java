package de.umr.chronicledb.index.tabplus.base;

import de.umr.chronicledb.common.query.cursor.impl.AbstractCursor;
import de.umr.chronicledb.common.query.range.Range;
import de.umr.chronicledb.common.util.Mutable;
import de.umr.chronicledb.index.TreeIndexVisitor;
import de.umr.chronicledb.index.tabplus.TABPlusIndexValueDescription;
import de.umr.chronicledb.index.tabplus.pages.IndexEntry;
import de.umr.chronicledb.index.tabplus.pages.TABPlusPage;
import de.umr.chronicledb.io.buffer.Buffer;

import java.io.IOException;
import java.util.*;

/**
 * A generic cursor for traversing an {@link AbstractTABPlusTree}. Please
 * see the {@link TreeIndexVisitor} interface for details.
 * @param <Key> The key type of the corresponding tree.
 * @param <Value> The value type of the corresponding tree.
 * @param <Result> The result type of the applied visitor.
 */
public final class VisitorCursor<Key extends Comparable<Key>, Value, Result> extends AbstractCursor<Result> {

    private class PathEntry {
        Buffer.ReadOnly<Long, TABPlusPage<Key, Value>> page;
        Iterator<?> pageEntries;

        public PathEntry(Buffer.ReadOnly<Long, TABPlusPage<Key, Value>> page, Iterator<?> entries) {
            this.page = page;
            this.pageEntries = entries;
        }
    }

    private final TABPlusIndexValueDescription<Key,Value> vd;
    private final AbstractQueryScope<Key,Value> scope;
    private final TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Key,Value>,Value,Result> v;

    private final Deque<AbstractTABPlusTree.TABPlusIndexEntry<Key,Value>> entries = new ArrayDeque<>();
    private final Deque<PathEntry> path = new ArrayDeque<>();

    private final Mutable<Result> next = new Mutable<>();
    private TreeIndexVisitor.Navigate lastResult;

    public VisitorCursor(TABPlusIndexValueDescription<Key, Value> vd, AbstractQueryScope<Key, Value> scope, TreeIndexVisitor<AbstractTABPlusTree.TABPlusIndexEntry<Key, Value>, Value, Result> v) {
        this.vd = vd;
        this.scope = scope;
        this.v = v;
    }

    @Override
    protected Optional<Result> doOpen() throws IOException {
        Buffer.ReadOnly<Long, TABPlusPage<Key, Value>> rootPage = scope.getRootReadOnly();
        var rie = scope.getRootIndexEntry();
        var entry = new AbstractTABPlusTree.TABPlusIndexEntry<>(rie.getChildId(),scope.getSnapshot().getKeyRange(),rie.getAggregates());
        entries.push(entry);
        lastResult = v.visitIndexEntry(TreeIndexVisitor.Navigate.DOWN, entry, next);
        return next.isEmpty() ? computeNext() : Optional.of(next.get());
    }

    @Override
    protected void doClose() {
        while (!path.isEmpty()) {
            path.pop().page.close();
        }
    }

    @Override
    protected Optional<Result> computeNext() throws IOException {
        next.reset();
        while ( next.isEmpty() && lastResult != TreeIndexVisitor.Navigate.TERMINATE ) {
            switch (lastResult) {
                case NEXT:
                    lastResult = handleNext();
                    break;
                case DOWN: {
                    lastResult = handleDown();
                    break;
                }
                case UP: {
                    lastResult = handleUp();
                    break;
                }
            }
        }
        return Optional.ofNullable(next.get());
    }

    private TreeIndexVisitor.Navigate handleNext() {
        if ( path.isEmpty() )
            return v.illegalMove(TreeIndexVisitor.Navigate.NEXT, next);

        PathEntry pe = path.peek();

        if ( !pe.pageEntries.hasNext() )
            return v.illegalMove(TreeIndexVisitor.Navigate.NEXT, next);

        Object element = pe.pageEntries.next();

        if ( element instanceof IndexEntry ) {
            var ie = (IndexEntry<Key,Value>) element;
            var leftKey = entries.pop().getKeyRange().getUpper();
            var range = new Range<>(leftKey,ie.getKey(),true,true);
            var entry = new AbstractTABPlusTree.TABPlusIndexEntry<>(ie.getChildId(), range, ie.getAggregates());
            entries.push(entry);
            return v.visitIndexEntry(TreeIndexVisitor.Navigate.NEXT, entry,next);
        }
        else {
            return v.visitElement(TreeIndexVisitor.Navigate.NEXT, (Value) element, next );
        }
    }

    private TreeIndexVisitor.Navigate handleDown() throws IOException {
        if ( !path.isEmpty() && path.peek().page.getValue().isLeaf() )
            return v.illegalMove(TreeIndexVisitor.Navigate.DOWN, next);



        var p = scope.getReadOnly(entries.peek().getPageId()).orElseThrow();
        if ( p.getValue().isIndex() ) {
            var iter = p.getValue().asIndex().iterateEntries(vd);
            var ie = iter.next();
            var parentRange = entries.peek().getKeyRange();
            var range = new Range<>(parentRange.getLower(),ie.getKey(),parentRange.isLowerInclusive(),true);
            var entry = new AbstractTABPlusTree.TABPlusIndexEntry<>(ie.getChildId(), range, ie.getAggregates());

            path.push( new PathEntry(p,iter));
            entries.push(entry);
            return v.visitIndexEntry(TreeIndexVisitor.Navigate.DOWN, entry, next);
        }
        else {
            var iter = p.getValue().asLeaf().iterateEntries();
            path.push( new PathEntry(p,iter));
            return v.visitElement(TreeIndexVisitor.Navigate.DOWN, iter.next(), next);
        }
    }

    private TreeIndexVisitor.Navigate handleUp() {
        // Nothing left
        if ( path.isEmpty() )
            return v.illegalMove(TreeIndexVisitor.Navigate.UP, next);

        var pe = path.pop();
        if ( pe.page.getValue().isIndex() )
            entries.pop();
        pe.page.close();

        return v.visitIndexEntry(TreeIndexVisitor.Navigate.UP, entries.peek(),next);
    }
}
