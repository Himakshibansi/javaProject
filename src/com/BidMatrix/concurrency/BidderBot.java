package com.BidMatrix.concurrency;

import com.BidMatrix.exception.BidRejectedException;
import com.BidMatrix.service.BidService;
import com.BidMatrix.util.Formatter;
import java.util.Random;

/** A simulated bidder: one Runnable per thread. Used by the admin's "competing bidders" demo. */
public class BidderBot implements Runnable {
    private final String name;
    private final int userId;
    private final int auctionId;
    private final long increment;
    private final long budget;
    private final BidService bidService;
    private final Random random = new Random();

    public BidderBot(String name, int userId, int auctionId, long increment, long budget, BidService bidService) {
        this.name = name;
        this.userId = userId;
        this.auctionId = auctionId;
        this.increment = increment;
        this.budget = budget;
        this.bidService = bidService;
    }

    @Override
    public void run() {
        try {
            while (true) {
                Thread.sleep(300 + random.nextInt(900));                 // "thinking time" (no busy waiting)
                long minimum = bidService.getMinimumNextBid(auctionId);
                if (minimum == 0) {
                    System.out.println("   [" + name + "] auction is over, leaving.");
                    return;
                }
                long amount = minimum + random.nextInt(3) * increment;
                if (amount > budget) {
                    System.out.println("   [" + name + "] budget exhausted (" + Formatter.money(budget) + "), leaving.");
                    return;
                }
                try {
                    bidService.placeBid(userId, auctionId, amount);
                    System.out.println("   [" + name + "] ACCEPTED  " + Formatter.money(amount));
                } catch (BidRejectedException e) {
                    System.out.println("   [" + name + "] rejected  (" + e.getMessage() + ")");
                }
            }
        } catch (InterruptedException e) {
            System.out.println("   [" + name + "] stopped by admin.");
            Thread.currentThread().interrupt();
        }
    }
}
