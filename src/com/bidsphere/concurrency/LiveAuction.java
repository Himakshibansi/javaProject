package com.bidsphere.concurrency;

import com.bidsphere.exception.BidRejectedException;
import com.bidsphere.exception.DatabaseException;
import com.bidsphere.model.Auction;
import java.sql.SQLException;
import java.time.LocalDateTime;
/**
 * The in-memory, thread-safe state of ONE running auction (a monitor).
 * Every method that touches shared state is synchronized on 'this', so only one thread
 * at a time can validate-and-update. That removes the race condition.
 *
 * The database write happens INSIDE the lock (via the DbAction lambda), and memory is only
 * updated AFTER the database write succeeded. So memory and database never disagree.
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

    /** CRITICAL SECTION. Returns the id of the bidder who was just outbid (0 if none). */
    public synchronized int placeBid(int bidderId, long amount, DbAction saveToDb) throws BidRejectedException {
        if (!open || LocalDateTime.now().isAfter(endTime)) {
            throw new BidRejectedException("This auction has ended.");
        }
        if (bidderId == sellerId) {
            throw new BidRejectedException("Sellers cannot bid on their own auction.");
        }
        if (bidderId == highestBidderId) {
            throw new BidRejectedException("You are already the highest bidder.");
        }
        long minimum = getMinimumNextBid();
        if (amount < minimum) {
            throw new BidRejectedException("Bid too low. Minimum allowed right now is " + minimum + ".");
        }
        try {
            saveToDb.run();                       // 1. persist first (transaction inside)
        } catch (SQLException e) {
            throw new DatabaseException("Could not save bid", e);
        }
        int previous = highestBidderId;           // 2. only now change memory
        highestBid = amount;
        highestBidderId = bidderId;
        version++;
        notifyAll();                              // wake every thread blocked in awaitChange()
        return previous;
    }

    /** Closes the auction exactly once. Returns false if it was already closed. */
    public synchronized boolean close(DbAction saveToDb) {
        if (!open) return false;
        try {
            saveToDb.run();
        } catch (SQLException e) {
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
}
