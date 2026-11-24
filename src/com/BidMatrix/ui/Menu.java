package com.BidMatrix.ui;

import com.BidMatrix.concurrency.AuctionWatcher;
import com.BidMatrix.concurrency.LiveAuction;
import com.BidMatrix.exception.BidRejectedException;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.exception.ValidationException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.User;
import com.BidMatrix.util.Formatter;
import java.util.List;
import java.util.Optional;

/**
 * Abstract parent of AdminMenu, SellerMenu and BidderMenu.
 * Shared screens (profile, notifications, auction details...) live here so they are written once.
 */
public abstract class Menu {
    /** A menu action that is allowed to throw. */
    @FunctionalInterface
    protected interface Action {
        void run() throws Exception;
    }

    protected final AppContext ctx;
    protected final ConsoleIO io;

    protected Menu(AppContext ctx, ConsoleIO io) {
        this.ctx = ctx;
        this.io = io;
    }

    /** Each role implements its own menu loop (runtime polymorphism). Returns when the user logs out. */
    public abstract void run(User user);

    /** Runs an action and turns known exceptions into friendly messages, so the program never crashes. */
    protected void safely(Action action) {
        try {
            action.run();
        } catch (ValidationException e) {
            io.println("  ! " + e.getMessage());
        } catch (BidRejectedException e) {
            io.println("  X BID REJECTED: " + e.getMessage());
        } catch (DatabaseException e) {
            io.println("  ! Database problem: " + e.getMessage() + (e.getCause() != null ? " (" + e.getCause().getMessage() + ")" : ""));
        } catch (java.util.NoSuchElementException e) {
            throw e;                                   // keyboard input ended: let Main shut down cleanly
        } catch (Exception e) {
            io.println("  ! Unexpected error: " + e);
        }
    }

    protected void header(User user) {
        io.println();
        io.println(Formatter.line('=', 60));
        io.println("  " + user.getDashboardTitle() + "  -  " + user.getUsername()
                + (ctx.notifications.count(user.getId()) > 0 ? "   [" + ctx.notifications.count(user.getId()) + " new notification(s)]" : ""));
        io.println(Formatter.line('=', 60));
    }

    // ------------------------------------------------------------ shared screens

    protected void showNotifications(User user) {
        List<String> messages = ctx.notifications.drain(user.getId());
        if (messages.isEmpty()) {
            io.println("  No new notifications.");
            return;
        }
        io.println("  --- Notifications ---");
        messages.forEach(m -> io.println("  * " + m));
    }

    protected void profileScreen(User user) {
        while (true) {
            io.println("\n  PROFILE");
            io.println("  Username : " + user.getUsername());
            io.println("  Email    : " + user.getEmail());
            io.println("  Role     : " + user.getRole());
            io.println("  1. Change email   2. Change password   0. Back");
            int choice = io.readInt("  Choice: ", 0, 2);
            if (choice == 0) return;
            if (choice == 1) {
                safely(() -> {
                    ctx.userService.updateEmail(user, io.readLine("  New email: "));
                    io.println("  Email updated.");
                });
            } else {
                safely(() -> {
                    String oldPw = io.readPassword("  Current password: ");
                    String newPw = io.readPassword("  New password (min 6 chars): ");
                    ctx.userService.changePassword(user, oldPw, newPw);
                    io.println("  Password changed.");
                });
            }
        }
    }

    protected void printAuctionTable(List<Auction> auctions) {
        if (auctions.isEmpty()) {
            io.println("  (no auctions to show)");
            return;
        }
        io.println(String.format("  %-4s %-24s %-10s %-14s %-10s %s", "ID", "Product", "Status", "Current/Start", "Bidder", "Time left"));
        io.println("  " + Formatter.line('-', 82));
        for (Auction a : auctions) {
            long shown = a.getHighestBidderId() == 0 ? a.getStartingPrice() : a.getHighestBid();
            String timeInfo = a.getStatus().name().equals("SCHEDULED") ? "starts " + Formatter.time(a.getStartTime())
                    : a.getStatus().name().equals("ACTIVE") ? Formatter.remaining(a.getEndTime()) : "-";
            io.println(String.format("  %-4d %-24s %-10s %-14s %-10s %s", a.getId(), cut(a.getProductName(), 24),
                    a.getStatus(), Formatter.money(shown), a.getHighestBidderName() == null ? "-" : cut(a.getHighestBidderName(), 10), timeInfo));
        }
    }

    protected void printAuctionDetails(int auctionId) {
        Auction a = ctx.auctionService.find(auctionId).orElseThrow(() -> new ValidationException("No auction with id " + auctionId));
        List<Bid> bids = ctx.auctionService.bidsOf(auctionId);
        io.println("\n  AUCTION #" + a.getId() + " - " + a.getProductName() + "  [" + a.getCategoryName() + "]");
        io.println("  Seller         : " + a.getSellerName());
        io.println("  Status         : " + a.getStatus());
        io.println("  Starting price : " + Formatter.money(a.getStartingPrice()) + "   min increment: " + Formatter.money(a.getMinIncrement()));
        io.println("  Runs           : " + Formatter.time(a.getStartTime()) + "  ->  " + Formatter.time(a.getEndTime()));
        if (a.getStatus().name().equals("ACTIVE")) io.println("  Time left      : " + Formatter.remaining(a.getEndTime()));
        io.println("  Highest bid    : " + (a.getHighestBidderId() == 0 ? "no bids yet"
                : Formatter.money(a.getHighestBid()) + " by " + a.getHighestBidderName()));
        if (a.getStatus().name().equals("ACTIVE")) io.println("  Next minimum   : " + Formatter.money(a.getMinimumNextBid()));
        io.println("  Total bids     : " + bids.size() + "   bidders: " + ctx.reportService.distinctBidders(auctionId));
        bids.stream().limit(5).forEach(b -> io.println("     " + Formatter.time(b.getPlacedAt()) + "  "
                + String.format("%-12s", b.getBidderName()) + Formatter.money(b.getAmount())));
    }

    /** Live view: a watcher thread prints every change; main thread waits for Enter, then interrupts it. */
    protected void watchLive(int auctionId) {
        watchLive(auctionId, null);
    }

    protected void watchLive(int auctionId, User currentUser) {
        Optional<Auction> opt = ctx.auctionService.find(auctionId);
        if (opt.isEmpty() || opt.get().getStatus() != com.BidMatrix.model.AuctionStatus.ACTIVE
                || opt.get().getEndTime().isBefore(java.time.LocalDateTime.now())) {
            io.println("  That auction is not running right now.");
            return;
        }
        Auction a = opt.get();
        List<Bid> bids = ctx.auctionService.bidsOf(auctionId);
        LiveAuction live = ctx.auctionService.findLive(auctionId).orElse(null);

        io.println();
        io.println("  " + Formatter.line('=', 60));
        io.println("  LIVE AUCTION #" + a.getId() + " - " + a.getProductName());
        io.println("  " + Formatter.line('=', 60));
        io.println("  Auction ID       : #" + a.getId());
        io.println("  Product          : " + a.getProductName() + " [" + a.getCategoryName() + "]");
        io.println("  Seller           : " + a.getSellerName());
        io.println("  Auction Status   : " + a.getStatus());
        io.println("  Current Highest  : " + (a.getHighestBidderId() == 0 ? "No bids yet (Starting: " + Formatter.money(a.getStartingPrice()) + ")" : Formatter.money(a.getHighestBid())));
        io.println("  Highest Bidder   : " + (a.getHighestBidderName() == null ? "-" : a.getHighestBidderName()));
        io.println("  Next Minimum Bid : " + Formatter.money(a.getMinimumNextBid()));
        io.println("  Total Bids       : " + bids.size());
        io.println("  Time Remaining   : " + Formatter.remaining(a.getEndTime()));
        io.println("  " + Formatter.line('=', 60));
        io.println("  Watching '" + a.getProductName() + "' live (polling every 1.5s).");
        io.println("  Press Enter to stop watching.\n");

        AuctionWatcher watcherTask = new AuctionWatcher(ctx, auctionId, currentUser, live, a.getProductName());
        Thread watcherThread = new Thread(watcherTask, "watcher-" + auctionId);
        watcherThread.start();

        io.readLine("");

        watcherTask.stop();
        watcherThread.interrupt();
        try {
            watcherThread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    protected static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max - 1) + "~"; }
}
