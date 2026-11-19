package de.umr.chronicledb.index.skiplist.pages;

import de.umr.chronicledb.index.data.TID;

public abstract class CacheEntry<Value> {

    public abstract TID getPrev();

    public abstract TID getFrugalPrev();

    public abstract Value getValue();

   public abstract void setNext(TID next);

    public abstract TID getNext();

    public abstract int getOffset();

}
