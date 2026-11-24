package com.BidMatrix.ui;

import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionResult;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.User;
import com.BidMatrix.util.Formatter;
import com.BidMatrix.util.Pager;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class BidderMenu extends Menu {
    private static final int RECENT_LIMIT = 5;
    private final Deque<Integer> recentlyViewed = new ArrayDeque<>();   // Deque used as a stack: newest first

    public BidderMenu(AppContext ctx, ConsoleIO io) { super(ctx, io); }

    @Override
    public void run(User user) {
        while (true) {
            header(user);
            io.println("  1. Browse live auctions");
            io.println("  2. Upcoming auctions");
            io.println("  3. Place a bid");
            io.println("  4. Watch an auction live");
            io.println("  5. My bidding history");
            io.println("  6. Auctions I won");
            io.println("  7. Recently viewed");
            io.println("  8. Notifications");
            io.println("  9. My profile");
            io.println("  0. Logout");
            switch (io.readInt("  Choice: ", 0, 9)) {
                case 1: safely(() -> browse(user)); break;
                case 2: safely(() -> printAuctionTable(ctx.auctionService.listScheduled())); break;
                case 3: safely(() -> placeBid(user, io.readInt("  Auction id: ", 1, Integer.MAX_VALUE))); break;
                case 4: safely(() -> watchLive(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE), user)); break;
                case 5: safely(() -> history(user)); break;
                case 6: safely(() -> wonAuctions(user)); break;
                case 7: safely(this::recent); break;
                case 8: showNotifications(user); break;
                case 9: profileScreen(user); break;
                default: return;
            }
        }
    }

    /** Paged list of live auctions (ending soonest first). n/p move between pages, a number opens an auction. */
    private void browse(User user) {
        List<Auction> active = ctx.auctionService.listActive();
        if (active.isEmpty()) {
            io.println("  No live auctions right now.");
            return;
        }
        Pager<Auction> pager = new Pager<>(active, 5);
        while (true) {
            printAuctionTable(pager.current());
            String in = io.readLine("  [n]ext  [p]revious  [auction id] open  [0] back: ").toLowerCase();
            if (in.equals("0")) return;
            if (in.equals("n") && !pager.next()) io.println("  You are on the last page.");
            else if (in.equals("p") && !pager.previous()) io.println("  You are on the first page.");
            else if (in.matches("\\d+")) {
                openAuction(user, Integer.parseInt(in));
                return;
            }
        }
    }

    private void openAuction(User user, int auctionId) {
        printAuctionDetails(auctionId);
        recentlyViewed.remove(auctionId);
        recentlyViewed.push(auctionId);                 // newest on top
        if (recentlyViewed.size() > RECENT_LIMIT) recentlyViewed.removeLast();
        io.println("\n  1. Place a bid   2. Watch live   0. Back");
        int c = io.readInt("  Choice: ", 0, 2);
        if (c == 1) safely(() -> placeBid(user, auctionId));
        if (c == 2) watchLive(auctionId, user);
    }

    private void placeBid(User user, int auctionId) throws Exception {
        long minimum = ctx.bidService.getMinimumNextBid(auctionId);
        if (minimum == 0) {
            io.println("  Auction #" + auctionId + " is not running.");
            return;
        }
        io.println("  Minimum acceptable bid right now: " + Formatter.money(minimum));
        long amount = io.readLong("  Your bid (Rs.): ", 1);
        ctx.bidService.placeBid(user.getId(), auctionId, amount);
        io.println("  OK  Bid accepted! You are the highest bidder at " + Formatter.money(amount) + ".");
    }

    private void history(User user) {
        List<Bid> bids = ctx.bidService.historyOf(user.getId());
        if (bids.isEmpty()) {
            io.println("  You have not placed any bids yet.");
            return;
        }
        io.println(String.format("  %-18s %-6s %-24s %s", "When", "Auct.", "Product", "Amount"));
        for (Bid b : bids) {
            io.println(String.format("  %-18s #%-5d %-24s %s", Formatter.time(b.getPlacedAt()), b.getAuctionId(),
                    cut(b.getProductName(), 24), Formatter.money(b.getAmount())));
        }
    }

    private void wonAuctions(User user) {
        List<AuctionResult> won = ctx.auctionService.resultsWonBy(user.getId());
        if (won.isEmpty()) {
            io.println("  You have not won any auctions yet.");
            return;
        }
        for (AuctionResult r : won) {
            io.println("  #" + r.getAuctionId() + "  " + r.getProductName() + "  for " + Formatter.money(r.getWinningAmount())
                    + "  (seller " + r.getSellerName() + ", closed " + Formatter.time(r.getClosedAt()) + ")");
        }
    }

    private void recent() {
        if (recentlyViewed.isEmpty()) {
            io.println("  Nothing viewed yet.");
            return;
        }
        for (int id : recentlyViewed) {                 // iterates newest -> oldest
            ctx.auctionService.find(id).ifPresent(a -> io.println("  #" + a.getId() + "  " + a.getProductName() + "  [" + a.getStatus() + "]"));
        }
    }
}
