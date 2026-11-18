package com.bidsphere.ui;

import java.io.Console;
import java.util.Scanner;

/** All keyboard input goes through here, so every menu validates input the same way. */
public class ConsoleIO {
    private final Scanner scanner = new Scanner(System.in);

    public void println(String text) { System.out.println(text); }

    public void println() { System.out.println(); }

    public String readLine(String prompt) {
        System.out.print(prompt);
        return scanner.nextLine().trim();      // throws NoSuchElementException if input ends (handled in Main)
    }

    public String readNonEmpty(String prompt) {
        while (true) {
            String s = readLine(prompt);
            if (!s.isEmpty()) return s;
            println("  Please type something.");
        }
    }

    public int readInt(String prompt, int min, int max) {
        while (true) {
            String s = readLine(prompt);
            try {
                int value = Integer.parseInt(s);           // wrapper class: String -> int
                if (value >= min && value <= max) return value;
                println("  Enter a number between " + min + " and " + max + ".");
            } catch (NumberFormatException e) {
                println("  That is not a valid whole number.");
            }
        }
    }

    public long readLong(String prompt, long min) {
        while (true) {
            String s = readLine(prompt).replace(",", "");
            try {
                long value = Long.parseLong(s);
                if (value >= min) return value;
                println("  Enter a number that is at least " + min + ".");
            } catch (NumberFormatException e) {
                println("  That is not a valid whole number.");
            }
        }
    }

    public boolean confirm(String prompt) {
        while (true) {
            String s = readLine(prompt + " (y/n): ").toLowerCase();
            if (s.equals("y") || s.equals("yes")) return true;
            if (s.equals("n") || s.equals("no")) return false;
        }
    }

    /** Hides the typed password when run in a real terminal (System.console() is null inside some IDEs). */
    public String readPassword(String prompt) {
        Console console = System.console();
        if (console != null) {
            char[] chars = console.readPassword(prompt);
            return chars == null ? "" : new String(chars);
        }
        return readLine(prompt);
    }

    public void pause() { readLine("\n  Press Enter to continue..."); }
}
