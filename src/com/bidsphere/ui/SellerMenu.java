package com.bidsphere.ui;

import com.bidsphere.model.AuctionResult;
import com.bidsphere.model.Category;
import com.bidsphere.model.Product;
import com.bidsphere.model.User;
import com.bidsphere.util.Formatter;
import java.time.LocalDateTime;
import java.util.List;

public class SellerMenu extends Menu {

    public SellerMenu(AppContext ctx, ConsoleIO io) { super(ctx, io); }

    @Override
    public void run(User user) {
        while (true) {
            header(user);
            io.println("  1. My products");
            io.println("  2. Add product");
            io.println("  3. Edit product");
            io.println("  4. Delete product");
            io.println("  5. Create auction");
            io.println("  6. My auctions");
            io.println("  7. Auction details / bids");
            io.println("  8. Cancel an auction");
            io.println("  9. My sales results");
            io.println(" 10. Notifications");
            io.println(" 11. My profile");
            io.println("  0. Logout");
            switch (io.readInt("  Choice: ", 0, 11)) {
                case 1: safely(() -> listProducts(user)); break;
                case 2: safely(() -> addProduct(user)); break;
                case 3: safely(() -> editProduct(user)); break;
                case 4: safely(() -> deleteProduct(user)); break;
                case 5: safely(() -> createAuction(user)); break;
                case 6: safely(() -> printAuctionTable(ctx.auctionService.listBySeller(user.getId()))); break;
                case 7: safely(() -> printAuctionDetails(io.readInt("  Auction id: ", 1, Integer.MAX_VALUE))); break;
                case 8: safely(() -> cancel(user)); break;
                case 9: safely(() -> sales(user)); break;
                case 10: showNotifications(user); break;
                case 11: profileScreen(user); break;
                default: return;
            }
        }
    }

    private void listProducts(User user) {
        List<Product> products = ctx.productService.listBySeller(user.getId());
        if (products.isEmpty()) {
            io.println("  You have no products yet. Choose 'Add product'.");
            return;
        }
        io.println(String.format("  %-4s %-26s %-16s %s", "ID", "Name", "Category", "Description"));
        for (Product p : products) {
            io.println(String.format("  %-4d %-26s %-16s %s", p.getId(), cut(p.getName(), 26), cut(p.getCategoryName(), 16), cut(p.getDescription(), 30)));
        }
    }

    private int chooseCategory() {
        List<Category> categories = ctx.productService.listCategories();
        for (int i = 0; i < categories.size(); i++) io.println("   " + (i + 1) + ". " + categories.get(i).getName());
        return categories.get(io.readInt("  Category number: ", 1, categories.size()) - 1).getId();
    }

    private void addProduct(User user) {
        String name = io.readNonEmpty("  Product name: ");
        String desc = io.readLine("  Description: ");
        int category = chooseCategory();
        Product p = ctx.productService.addProduct(user.getId(), category, name, desc);
        io.println("  Product added with id " + p.getId() + ".");
    }

    private void editProduct(User user) {
        listProducts(user);
        int id = io.readInt("  Product id to edit: ", 1, Integer.MAX_VALUE);
        Product p = ctx.productService.getOwned(user.getId(), id);
        String name = io.readLine("  New name [" + p.getName() + "]: ");
        String desc = io.readLine("  New description [" + cut(p.getDescription(), 30) + "]: ");
        int category = io.confirm("  Change category?") ? chooseCategory() : p.getCategoryId();
        ctx.productService.edit(user.getId(), id, name.isEmpty() ? p.getName() : name,
                desc.isEmpty() ? p.getDescription() : desc, category);
        io.println("  Product updated.");
    }

    private void deleteProduct(User user) {
        listProducts(user);
        int id = io.readInt("  Product id to delete: ", 1, Integer.MAX_VALUE);
        if (io.confirm("  Really delete product #" + id + "?")) {
            ctx.productService.delete(user.getId(), id);
            io.println("  Product deleted.");
        }
    }

    private void createAuction(User user) {
        listProducts(user);
        int productId = io.readInt("  Product id to auction: ", 1, Integer.MAX_VALUE);
        ctx.productService.getOwned(user.getId(), productId);            // fail early if not theirs
        long start = io.readLong("  Starting price (Rs.): ", 1);
        long increment = io.readLong("  Minimum bid increment (Rs.): ", 1);
        int delay = io.readInt("  Starts in how many minutes? (0 = right now): ", 0, 60 * 24 * 30);
        int duration = io.readInt("  Duration in minutes: ", 1, 60 * 24 * 30);
        LocalDateTime startTime = LocalDateTime.now().plusMinutes(delay);
        com.bidsphere.model.Auction auction = ctx.auctionService.createAuction(user.getId(), productId, start, increment, startTime, startTime.plusMinutes(duration));
        io.println("  Auction #" + auction.getId() + " created (" + auction.getStatus() + "). It closes automatically at "
                + Formatter.time(auction.getEndTime()) + ".");
    }

    private void cancel(User user) {
        printAuctionTable(ctx.auctionService.listBySeller(user.getId()));
        int id = io.readInt("  Auction id to cancel: ", 1, Integer.MAX_VALUE);
        if (io.confirm("  Cancel auction #" + id + "?")) {
            ctx.auctionService.cancelAuction(id, user.getId(), false);
            io.println("  Auction cancelled.");
        }
    }

    private void sales(User user) {
        List<AuctionResult> results = ctx.auctionService.resultsForSeller(user.getId());
        if (results.isEmpty()) {
            io.println("  No finished auctions yet.");
            return;
        }
        for (AuctionResult r : results) {
            io.println("  #" + r.getAuctionId() + "  " + r.getProductName() + "  -> "
                    + (r.hasWinner() ? Formatter.money(r.getWinningAmount()) + " to " + r.getWinnerName() : "no bids"));
        }
    }
}
