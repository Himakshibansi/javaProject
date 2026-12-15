package com.BidMatrix.ui;

import com.BidMatrix.concurrency.BidderBot;
import com.BidMatrix.concurrency.RaceConditionDemo;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionResult;
import com.BidMatrix.model.Category;
import com.BidMatrix.model.User;
import com.BidMatrix.util.ConceptsDemo;
import com.BidMatrix.util.Formatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class AdminMenu extends Menu {

    public AdminMenu(AppContext ctx, ConsoleIO io) { super(ctx, io); }

    @Override
    public void run(User admin) {
        while (true) {
            header(admin);
            io.println("  --- Users ---                      --- Auctions ---");
            io.println("   1. List users                      5. All auctions");
            io.println("   2. Activate / deactivate user      6. Auction details");
            io.println("   3. Delete user                     7. Force-close auction now");
            io.println("   4. Categories (list / add)         8. Cancel auction");
            io.println("  --- Reports & files ---             9. View auction summary file");
            io.println("  10. Statistics                     11. Highest-value sales");
            io.println("  12. Export CSV files               13. Import categories from CSV");
            io.println("  --- Concurrency & Java demos ---");
            io.println("  14. Simulate competing bidders (threads)");
            io.println("  15. Race-condition demo            16. Java concepts demo");
            io.println("  17. Notifications                  18. My profile        0. Logout");
            switch (io.readInt("  Choice: ", 0, 18)) {
                case 1: safely(this::listUsers); break;
                case 2: safely(() -> toggleUser(admin)); break;
                case 3: safely(() -> deleteUser(admin)); break;
                case 4: safely(this::categories); break;
                case 5: safely(() -> printAuctionTable(ctx.auctionService.listAll())); break;
                case 6: safely(() -> printAuctionDetails(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE))); break;
                case 7: safely(this::forceClose); break;
                case 8: safely(() -> cancel(admin)); break;
                case 9: safely(() -> io.println(ctx.auctionService.readSummary(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE)))); break;
                case 10: safely(this::statistics); break;
                case 11: safely(this::topSales); break;
                case 12: safely(this::export); break;
                case 13: safely(this::importCategories); break;
                case 14: safely(this::simulate); break;
                case 15: safely(() -> RaceConditionDemo.run()); break;
                case 16: ConceptsDemo.run(); break;
                case 17: showNotifications(admin); break;
                case 18: profileScreen(admin); break;
                default: return;
            }
        }
    }

    private void listUsers() {
        io.println(String.format("  %-4s %-16s %-28s %-8s %s", "ID", "Username", "Email", "Role", "Active"));
        for (User u : ctx.userService.listUsers()) {
            io.println(String.format("  %-4d %-16s %-28s %-8s %s", u.getId(), cut(u.getUsername(), 16), cut(u.getEmail(), 28), u.getRole(), u.isActive() ? "yes" : "NO"));
        }
    }

    private void toggleUser(User admin) {
        listUsers();
        int id = io.readInt("  User id: ", 1, Integer.MAX_VALUE);
        boolean activate = io.confirm("  Activate this user? (n = deactivate)");
        ctx.userService.setActive(id, activate, admin);
        io.println("  User " + (activate ? "activated." : "deactivated."));
    }

    private void deleteUser(User admin) {
        listUsers();
        int id = io.readInt("  User id to delete: ", 1, Integer.MAX_VALUE);
        if (io.confirm("  Permanently delete user #" + id + "?")) {
            ctx.userService.delete(id, admin);
            io.println("  User deleted.");
        }
    }

    private void categories() {
        for (Category c : ctx.productService.listCategories()) io.println("   - " + c.getName());
        if (io.confirm("  Add a new category?")) {
            ctx.productService.addCategory(io.readNonEmpty("  Name: "));
            io.println("  Category added.");
        }
    }

    private void forceClose() {
        int id = io.readInt("  Auction id to close now: ", 1, Integer.MAX_VALUE);
        if (ctx.auctionService.find(id).isEmpty()) {
            io.println("  No auction with id " + id + ".");
            return;
        }
        boolean closed = ctx.auctionService.closeAuction(id);
        if (closed) {
            io.println("  Auction closed. Result saved.");
        } else {
            io.println("  Auction #" + id + " was already closed or cancelled.");
        }
        ctx.auctionService.find(id).ifPresent(a -> printAuctionDetails(a.getId()));
    }

    private void cancel(User admin) {
        List<Auction> active = ctx.auctionService.listActive();
        if (active.isEmpty()) {
            io.println("  No active auctions right now.");
            return;
        }
        io.println("\n  --- Active Auctions ---");
        printAuctionTable(active);
        int id = io.readInt("  Auction id to cancel: ", 1, Integer.MAX_VALUE);
        printAuctionDetails(id);
        if (io.confirm("  Are you sure you want to CANCEL auction #" + id + "? (Admin cancel: no winner declared, bid history preserved)")) {
            ctx.auctionService.cancelAuctionByAdmin(id, admin.getId());
            io.println("  OK  Auction #" + id + " cancelled by administrator. Seller and bidders notified.");
        } else {
            io.println("  Operation cancelled.");
        }
    }

    private void statistics() {
        io.println("\n  AUCTION STATISTICS");
        for (Map.Entry<String, String> e : ctx.reportService.statistics().entrySet()) {
            io.println(String.format("  %-22s: %s", e.getKey(), e.getValue()));
        }
    }

    private void topSales() {
        List<AuctionResult> top = ctx.reportService.topSales(5, 0);
        if (top.isEmpty()) {
            io.println("  No completed sales yet.");
            return;
        }
        int rank = 1;
        for (AuctionResult r : top) {
            io.println("  " + rank++ + ". " + Formatter.money(r.getWinningAmount()) + "  " + r.getProductName() + "  (winner " + r.getWinnerName() + ")");
        }
    }

    private void export() {
        io.println("  Exported " + ctx.reportService.exportAuctions("data/export/auctions.csv") + " auctions  -> data/export/auctions.csv");
        io.println("  Exported " + ctx.reportService.exportBids("data/export/bids.csv") + " bids      -> data/export/bids.csv");
        io.println("  Exported " + ctx.reportService.exportResults("data/export/results.csv") + " results   -> data/export/results.csv");
    }

    private void importCategories() {
        String file = io.readLine("  CSV file path [data/categories_sample.csv]: ");
        int added = ctx.productService.importCategories(file.isEmpty() ? "data/categories_sample.csv" : file);
        io.println("  Imported " + added + " new categor" + (added == 1 ? "y." : "ies."));
    }

    /** Starts several bidder threads against one live auction, then waits for them (join) with a time limit. */
    private void simulate() throws InterruptedException {
        List<Auction> active = ctx.auctionService.listActive();
        printAuctionTable(active);
        if (active.isEmpty()) {
            io.println("  Ask a seller to create an auction first (or create one as a seller).");
            return;
        }
        int auctionId = io.readInt("  Auction id to simulate on: ", 1, Integer.MAX_VALUE);
        Auction a = ctx.auctionService.find(auctionId).filter(x -> ctx.auctionService.findLive(x.getId()).isPresent())
                .orElseThrow(() -> new com.BidMatrix.exception.ValidationException("That auction is not running."));
        int botCount = io.readInt("  Number of bidder threads (2-6): ", 2, 6);
        int seconds = io.readInt("  Maximum seconds to run (5-120): ", 5, 120);

        String[] names = {"bot_asha", "bot_ravi", "bot_meera", "bot_karan", "bot_diya", "bot_zoya"};
        Random random = new Random();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < botCount; i++) {
            User bot = ctx.userService.getOrCreateBot(names[i]);
            long budget = a.getMinimumNextBid() + (5 + random.nextInt(40)) * a.getMinIncrement();
            Thread t = new Thread(new BidderBot(names[i], bot.getId(), auctionId, a.getMinIncrement(), budget, ctx.bidService), names[i]);
            threads.add(t);
        }
        io.println("  Starting " + botCount + " bidder threads...\n");
        threads.forEach(Thread::start);

        long deadline = System.currentTimeMillis() + seconds * 1000L;
        for (Thread t : threads) {
            t.join(Math.max(1, deadline - System.currentTimeMillis()));   // wait, but not forever
        }
        for (Thread t : threads) {
            if (t.isAlive()) t.interrupt();                               // time is up: ask them to stop
        }
        for (Thread t : threads) t.join();
        io.println("\n  All bidder threads finished. Current state:");
        printAuctionDetails(auctionId);
    }
    public void samplerun(User admin) {
        while (true) {
            header(admin);
            io.println("  --- Users ---                      --- Auctions ---");
            io.println("   1. List users                      5. All auctions");
            io.println("   2. Activate / deactivate user      6. Auction details");
            io.println("   3. Delete user                     7. Force-close auction now");
            io.println("   4. Categories (list / add)         8. Cancel auction");
            io.println("  --- Reports & files ---             9. View auction summary file");
            io.println("  10. Statistics                     11. Highest-value sales");
            io.println("  12. Export CSV files               13. Import categories from CSV");
            io.println("  --- Concurrency & Java demos ---");
            io.println("  14. Simulate competing bidders (threads)");
            io.println("  15. Race-condition demo            16. Java concepts demo");
            io.println("  17. Notifications                  18. My profile        0. Logout");
            switch (io.readInt("  Choice: ", 0, 18)) {
                case 1: safely(this::listUsers); break;
                case 2: safely(() -> toggleUser(admin)); break;
                case 3: safely(() -> deleteUser(admin)); break;
                case 4: safely(this::categories); break;
                case 5: safely(() -> printAuctionTable(ctx.auctionService.listAll())); break;
                case 6: safely(() -> printAuctionDetails(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE))); break;
                case 7: safely(this::forceClose); break;
                case 8: safely(() -> cancel(admin)); break;
                case 9: safely(() -> io.println(ctx.auctionService.readSummary(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE)))); break;
                case 10: safely(this::statistics); break;
                case 11: safely(this::topSales); break;
                case 12: safely(this::export); break;
                case 13: safely(this::importCategories); break;
                case 14: safely(this::simulate); break;
                case 15: safely(() -> RaceConditionDemo.run()); break;
                case 16: ConceptsDemo.run(); break;
                case 17: showNotifications(admin); break;
                case 18: profileScreen(admin); break;
                default: return;
            }
        }
    }
}
