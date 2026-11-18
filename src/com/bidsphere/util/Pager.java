package com.bidsphere.util;

import java.util.ArrayList;
import java.util.List;
import java.util.ListIterator;

/**
 * GENERIC class: Pager<Auction>, Pager<User>, Pager<Bid> all work with the same code.
 * Uses a ListIterator to move forward AND backward through pages.
 */
public class Pager<T> {
    private final List<T> items;
    private final int pageSize;
    private final ListIterator<List<T>> pages;
    private List<T> current;

    public Pager(List<? extends T> source, int pageSize) {      // wildcard: accepts List<Auction> for Pager<Object> etc.
        this.items = new ArrayList<>(source);
        this.pageSize = pageSize;
        List<List<T>> chunks = new ArrayList<>();
        for (int i = 0; i < items.size(); i += pageSize) {
            chunks.add(items.subList(i, Math.min(i + pageSize, items.size())));
        }
        if (chunks.isEmpty()) chunks.add(new ArrayList<>());
        this.pages = chunks.listIterator();
        this.current = pages.next();
    }

    public List<T> current() { return current; }

    public boolean next() {
        if (!pages.hasNext()) return false;
        current = pages.next();
        // ListIterator quirk: after next() the cursor is AFTER the element we just got.
        return true;
    }

    public boolean previous() {
        // current page is the element just before the cursor; step back over it, then once more
        if (!pages.hasPrevious()) return false;
        pages.previous();                    // moves over 'current'
        if (!pages.hasPrevious()) { pages.next(); return false; }
        current = pages.previous();          // the page before current
        pages.next();                        // put cursor back after it
        return true;
    }

    public int pageSize() { return pageSize; }
    public int totalItems() { return items.size(); }
}
