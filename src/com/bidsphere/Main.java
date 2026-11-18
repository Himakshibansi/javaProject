package com.bidsphere;

import com.bidsphere.exception.DatabaseException;
import com.bidsphere.ui.AppContext;
import com.bidsphere.ui.ConsoleIO;
import com.bidsphere.ui.MainMenu;
import java.util.NoSuchElementException;

public class Main {
    public static void main(String[] args) {
        AppContext ctx = new AppContext();
        try {
            ctx.start();
            new MainMenu(ctx, new ConsoleIO()).run();
        } catch (DatabaseException e) {
            System.err.println("\nCould not start BidSphere: " + e.getMessage());
            if (e.getCause() != null) System.err.println("Reason: " + e.getCause().getMessage());
        } catch (NoSuchElementException e) {
            System.out.println("\n(input closed)");
        } finally {
            ctx.shutdown();
        }
        System.out.println("Goodbye!");
    }
}
