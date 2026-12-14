package com.BidMatrix.concurrency;

import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionStatus;
import com.BidMatrix.model.User;
import com.BidMatrix.ui.AppContext;
import com.BidMatrix.util.Formatter;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Periodically polls MySQL for auction updates across separate processes using a ScheduledExecutorService.
 * Automatically displays new bids, outbid alerts, and final auction results.
 * Synchronizes the local LiveAuction object and wakes up any threads blocked in awaitChange().
 */
public class AuctionWatcher implements Runnable {
    private final LiveAuction auction;
    private final String title;
    private final AppContext ctx;
    private final int auctionId;
    private final User currentUser;

    private ScheduledExecutorService scheduler;
    private volatile boolean running = true;
    private long lastHighestBid;
    private int lastHighestBidderId;
    private int lastBidCount;
    private boolean baselineLoaded = false;

    /** Legacy constructor for JVM-local LiveAuction monitoring. */
    public AuctionWatcher(LiveAuction auction, String title) {
        this(null, auction != null ? auction.getId() : 0, null, auction, title);
    }

    /** Primary constructor for live terminal watching with database synchronization. */
    public AuctionWatcher(AppContext ctx, int auctionId, User currentUser, LiveAuction auction, String title) {
        this.ctx = ctx;
        this.auctionId = auctionId;
        this.currentUser = currentUser;
        this.auction = auction;
        this.title = title;
    }

    @Override
    public void run() {
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "auction-poller-" + auctionId);
            t.setDaemon(true);
            return t;
        });

        // Initialize baseline from DB or LiveAuction
        if (ctx != null) {
            try {
                Optional<Auction> opt = ctx.auctionService.find(auctionId);
                if (opt.isPresent()) {
                    Auction a = opt.get();
                    lastHighestBid = a.getHighestBid();
                    lastHighestBidderId = a.getHighestBidderId();
                    lastBidCount = ctx.auctionService.bidsOf(auctionId).size();
                    baselineLoaded = true;
                }
            } catch (Exception e) {
                // Ignore transient initial lookup error
            }
        } else if (auction != null) {
            lastHighestBid = auction.getHighestBid();
            lastHighestBidderId = auction.getHighestBidderId();
            baselineLoaded = true;
        }

        // Start scheduled database polling every 1500ms
        scheduler.scheduleWithFixedDelay(this::poll, 1500, 1500, TimeUnit.MILLISECONDS);

        // Keep current thread running until stopped or interrupted
        try {
            while (running && !Thread.currentThread().isInterrupted()) {
                Thread.sleep(200);
            }
        } catch (InterruptedException e) {
            // User pressed Enter or stopped
        } finally {
            stop();
        }
    }

    private void poll() {
        if (!running) return;
        try {
            if (ctx == null) {
                // If no AppContext (legacy unit test mode), rely on LiveAuction version
                if (auction != null && auction.getHighestBid() != lastHighestBid) {
                    System.out.println("\n  >> [" + title + "] New highest bid: "
                            + Formatter.money(auction.getHighestBid()) + "  (next minimum "
                            + Formatter.money(auction.getMinimumNextBid()) + ")");
                    lastHighestBid = auction.getHighestBid();
                }
                return;
            }

            Optional<Auction> opt = ctx.auctionService.find(auctionId);
            if (opt.isEmpty()) return;
            Auction a = opt.get();
            int currentBidCount = ctx.auctionService.bidsOf(auctionId).size();

            // Check if auction is finished or expired or cancelled
            if (a.getStatus() != AuctionStatus.ACTIVE || LocalDateTime.now().isAfter(a.getEndTime())) {
                if (auction != null) auction.refreshFrom(a);
                System.out.println();
                System.out.println("  " + Formatter.line('=', 55));
                if (a.getStatus() == AuctionStatus.CANCELLED) {
                    System.out.println("  [AUCTION CANCELLED]");
                    System.out.println("  LIVE AUCTION #" + a.getId() + " - " + a.getProductName());
                    System.out.println("  This auction was CANCELLED by an administrator.");
                    System.out.println("  No winner declared. Bid history preserved.");
                } else {
                    System.out.println("  [AUCTION FINISHED]");
                    System.out.println("  LIVE AUCTION #" + a.getId() + " - " + a.getProductName());
                    System.out.println("  Auction status: " + a.getStatus());
                    if (a.getHighestBidderId() != 0) {
                        System.out.println("  Final Highest Bid : " + Formatter.money(a.getHighestBid()));
                        System.out.println("  Winner            : " + (a.getHighestBidderName() != null ? a.getHighestBidderName() : "User #" + a.getHighestBidderId()));
                    } else {
                        System.out.println("  Final Result      : Ended with no bids.");
                    }
                }
                System.out.println("  Total Bids Placed : " + currentBidCount);
                System.out.println("  " + Formatter.line('=', 55));
                System.out.println("  Press Enter to return to menu...");
                stop();
                return;
            }

            if (!baselineLoaded) {
                lastHighestBid = a.getHighestBid();
                lastHighestBidderId = a.getHighestBidderId();
                lastBidCount = currentBidCount;
                baselineLoaded = true;
                if (auction != null) auction.refreshFrom(a);
                return;
            }

            // Check if highest bid or bidder changed
            boolean bidChanged = (a.getHighestBid() != lastHighestBid) || (a.getHighestBidderId() != lastHighestBidderId);
            if (bidChanged || currentBidCount != lastBidCount) {
                // Refresh in-memory LiveAuction monitor and wake local threads
                if (auction != null) {
                    auction.refreshFrom(a);
                }

                // Print the new bid update
                System.out.println();
                System.out.println("  [NEW BID RECEIVED]");
                System.out.println();
                System.out.println("  LIVE AUCTION #" + a.getId());
                System.out.println("  Product          : " + a.getProductName());
                System.out.println("  Highest Bid      : " + Formatter.money(a.getHighestBid()));
                System.out.println("  Highest Bidder   : " + (a.getHighestBidderName() != null ? a.getHighestBidderName() : "User #" + a.getHighestBidderId()));
                System.out.println("  Next Minimum Bid : " + Formatter.money(a.getMinimumNextBid()));
                System.out.println("  Total Bids       : " + currentBidCount);
                System.out.println("  Time Left        : " + Formatter.remaining(a.getEndTime()));

                // Check if the current user was outbid
                if (currentUser != null && lastHighestBidderId == currentUser.getId()
                        && a.getHighestBidderId() != currentUser.getId() && a.getHighestBidderId() != 0) {
                    System.out.println("  *** NOTIFICATION: You have been OUTBID on this auction! ***");
                }

                lastHighestBid = a.getHighestBid();
                lastHighestBidderId = a.getHighestBidderId();
                lastBidCount = currentBidCount;
            }
        } catch (Exception e) {
            // Handle database connection failures gracefully: do not crash the scheduler thread
        }
    }

    public void stop() {
        running = false;
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdownNow();
        }
    }
   
    public boolean isRunning() { return running; }
}
