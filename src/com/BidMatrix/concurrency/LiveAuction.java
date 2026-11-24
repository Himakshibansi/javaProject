package com.BidMatrix.concurrency;

import com.BidMatrix.exception.BidRejectedException;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionStatus;
import java.sql.SQLException;
import java.time.LocalDateTime;

/**
 * The in-memory, thread-safe state of ONE running auction (a monitor).
 * Every method that touches shared state is synchronized on 'this', so only one thread
 * at a time can modify local state within the JVM.
 *
 * For cross-process concurrency, database transactions with row-level locks
 * (SELECT ... FOR UPDATE) remain the authoritative source of truth.
 * After database transactions commit or when polling discovers new bids,
 * this object is refreshed to reflect the latest values and notify local watchers.
 */
public class LiveAuction {
    private final int id;
    private final int sellerId;
    private final long startingPrice;
    private final long minIncrement;
    private final LocalDateTime endTime;
    private long highestBid;
    private int highestBidderId;     // 0 = nobody yet
    private boolean open = true;
    private int version = 0;         // changes on every update; watchers wait for it to change

    public LiveAuction(Auction a) {
        this.id = a.getId();
        this.sellerId = a.getSellerId();
        this.startingPrice = a.getStartingPrice();
        this.minIncrement = a.getMinIncrement();
        this.endTime = a.getEndTime();
        this.highestBid = a.getHighestBid();
        this.highestBidderId = a.getHighestBidderId();
    }

    /**
     * CRITICAL SECTION. Coordinates with the database transaction.
     * Returns the id of the bidder who was just outbid (0 if none).
     */
    public synchronized int placeBid(int bidderId, long amount, DbAction saveToDb) throws BidRejectedException {
        if (!open || LocalDateTime.now().isAfter(endTime)) {
            throw new BidRejectedException("This auction has ended.");
        }
        if (bidderId == sellerId) {
            throw new BidRejectedException("Sellers cannot bid on their own auction.");
        }
        try {
            saveToDb.run();                       // 1. persist first (authoritative DB transaction inside)
        } catch (SQLException e) {
            throw new DatabaseException("Could not save bid", e);
        }
        int previous = highestBidderId;
        highestBid = amount;
        highestBidderId = bidderId;
        version++;
        notifyAll();                              // wake every thread blocked in awaitChange()
        return previous;
    }

    /** Synchronizes state after a database update has completed. */
    public synchronized void syncWithDb(long newHighestBid, int newHighestBidderId) {
        this.highestBid = newHighestBid;
        this.highestBidderId = newHighestBidderId;
        this.version++;
        notifyAll();
    }

    /** Refreshes this in-memory object from the latest database record. */
    public synchronized void refreshFrom(Auction a) {
        boolean changed = false;
        if (a.getHighestBid() != this.highestBid || a.getHighestBidderId() != this.highestBidderId) {
            this.highestBid = a.getHighestBid();
            this.highestBidderId = a.getHighestBidderId();
            changed = true;
        }
        if (a.getStatus() != AuctionStatus.ACTIVE && this.open) {
            this.open = false;
            changed = true;
        }
        if (changed) {
            this.version++;
            notifyAll();
        }
    }

    /** Marks this auction as closed and notifies watchers. */
    public synchronized void updateClosed() {
        if (this.open) {
            this.open = false;
            this.version++;
            notifyAll();
        }
    }

    /** Closes the auction exactly once. Returns false if it was already closed. */
    public synchronized boolean close(DbAction saveToDb) {
        if (!open) return false;
        try {
            saveToDb.run();
        } catch (SQLException | BidRejectedException e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new DatabaseException("Could not close auction", e);
        }
        open = false;
        version++;
        notifyAll();
        return true;
    }

    /**
     * GUARDED BLOCK. Sleeps (no CPU used) until the auction changes after 'lastSeenVersion'.
     * wait() gives up the lock while sleeping; it is in a while-loop because a thread may wake
     * up spuriously, and the condition must be re-checked after every wake-up.
     */
    public synchronized int awaitChange(int lastSeenVersion) throws InterruptedException {
        while (version == lastSeenVersion) {
            wait();
        }
        return version;
    }

    public synchronized int getVersion() { return version; }
    public synchronized boolean isOpen() { return open; }
    public synchronized long getHighestBid() { return highestBid; }
    public synchronized int getHighestBidderId() { return highestBidderId; }

    public synchronized long getMinimumNextBid() {
        return highestBidderId == 0 ? startingPrice : highestBid + minIncrement;
    }

    public int getId() { return id; }
    public long getMinIncrement() { return minIncrement; }
    public int getSellerId() { return sellerId; }
    public LocalDateTime getEndTime() { return endTime; }
}
