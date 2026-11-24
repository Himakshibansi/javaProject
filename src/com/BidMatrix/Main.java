package com.BidMatrix;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.ui.AppContext;
import com.BidMatrix.ui.ConsoleIO;
import com.BidMatrix.ui.MainMenu;
import java.util.NoSuchElementException;

public class Main {
    public static void main(String[] args) {
        AppContext ctx = new AppContext();
        try {
            ctx.start();
            new MainMenu(ctx, new ConsoleIO()).run();
        } catch (DatabaseException e) {
            System.err.println("\nCould not start BidMatrix: " + e.getMessage());
            if (e.getCause() != null) System.err.println("Reason: " + e.getCause().getMessage());
        } catch (NoSuchElementException e) {
            System.out.println("\n(input closed)");
        } finally {
            ctx.shutdown();
        }
        System.out.println("Goodbye!");
    }
}
