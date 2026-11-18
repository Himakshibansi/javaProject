package com.bidsphere.concurrency;

import com.bidsphere.util.Formatter;

/** Prints live updates for one auction. The viewer's menu interrupts this thread to stop it. */
public class AuctionWatcher implements Runnable {
    private final LiveAuction auction;
    private final String title;

    public AuctionWatcher(LiveAuction auction, String title) {
        this.auction = auction;
        this.title = title;
    }

    @Override
    public void run() {
        int seen = auction.getVersion();
        try {
            while (true) {
                seen = auction.awaitChange(seen);                 // sleeps until a bid arrives or auction closes
                if (!auction.isOpen()) {
                    System.out.println("\n  >> [" + title + "] AUCTION CLOSED. Final bid: "
                            + Formatter.money(auction.getHighestBid()));
                    return;
                }
                System.out.println("\n  >> [" + title + "] New highest bid: "
                        + Formatter.money(auction.getHighestBid()) + "  (next minimum "
                        + Formatter.money(auction.getMinimumNextBid()) + ")");
            }
        } catch (InterruptedException e) {
            // user pressed Enter: just stop
        }
    }
}
