package com.BidMatrix.ui;

import com.BidMatrix.exception.AuthenticationException;
import com.BidMatrix.exception.ValidationException;
import com.BidMatrix.model.Role;
import com.BidMatrix.model.User;

/** The first screen: choose how to log in (Bidder / Seller / Admin) or register. */
public class MainMenu {
    private final AppContext ctx;
    private final ConsoleIO io;

    public MainMenu(AppContext ctx, ConsoleIO io) {
        this.ctx = ctx;
        this.io = io;
    }

public void run() {
    while (true) {
        io.println();
        io.println("╔════════════════════════════════════════════════════════════╗");
        io.println("║                    BIDMATRIX AUCTIONS                    ║");
        io.println("║                  Real-Time Auction Portal                ║");
        io.println("╠════════════════════════════════════════════════════════════╣");
        io.println("║  1. Login as BIDDER                                      ║");
        io.println("║     Browse auctions and place bids                       ║");
        io.println("║                                                          ║");
        io.println("║  2. Login as SELLER                                      ║");
        io.println("║     List products and manage auctions                    ║");
        io.println("║                                                          ║");
        io.println("║  3. Login as ADMIN                                       ║");
        io.println("║     Administrative dashboard                             ║");
        io.println("║                                                          ║");
        io.println("║  4. Register a New Account                               ║");
        io.println("║                                                          ║");
        io.println("║  0. Exit Application                                     ║");
        io.println("╚════════════════════════════════════════════════════════════╝");

        switch (io.readInt("  Enter Choice: ", 0, 4)) {
            case 1: login(Role.BIDDER); break;
            case 2: login(Role.SELLER); break;
            case 3: login(Role.ADMIN); break;
            case 4: register(); break;
            default: return;
        }
    }
}

    private void login(Role role) {
        io.println("\n  --- " + role + " LOGIN ---");
        String username = io.readLine("  Username: ");
        String password = io.readPassword("  Password: ");
        try {
            User user = ctx.authService.login(username, password, role);
            io.println("  Welcome, " + user.getUsername() + "!");
            Menu menu = createMenu(user.getRole());          // runtime polymorphism: one variable, three behaviours
            menu.run(user);
            io.println("  Logged out.");
        } catch (AuthenticationException e) {
            io.println("  ! Login failed: " + e.getMessage());
        }
    }

    private Menu createMenu(Role role) {
        switch (role) {
            case ADMIN:  return new AdminMenu(ctx, io);
            case SELLER: return new SellerMenu(ctx, io);
            default:     return new BidderMenu(ctx, io);
        }
    }

    private void register() {
        io.println("\n  --- CREATE ACCOUNT ---");
        io.println("  1. I want to BUY (Bidder)   2. I want to SELL (Seller)   0. Back");
        int type = io.readInt("  Choice: ", 0, 2);
        if (type == 0) return;
        try {
            String username = io.readLine("  Username (3-20 letters/digits/_): ");
            String email = io.readLine("  Email: ");
            String password = io.readPassword("  Password (min 6 chars): ");
            String again = io.readPassword("  Repeat password: ");
            if (!password.equals(again)) throw new ValidationException("Passwords do not match.");
            User user = ctx.authService.register(username, email, password, type == 1 ? Role.BIDDER : Role.SELLER);
            io.println("  Account created! You can now log in as " + user.getRole() + ".");
        } catch (ValidationException e) {
            io.println("  ! " + e.getMessage());
        }
    }
}
