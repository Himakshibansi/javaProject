package com.BidMatrix.util;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Display helpers. Note the OVERLOADED money() methods (same name, different parameters). */
public final class Formatter {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd-MMM HH:mm:ss", Locale.ENGLISH);

    private Formatter() { }

    public static String money(long amount) { return money(amount, "Rs."); }

    public static String money(long amount, String symbol) {
        return symbol + " " + String.format(Locale.US, "%,d", amount);
    }

    public static String time(LocalDateTime t) { return t == null ? "-" : t.format(TIME); }

    /** "1h 05m 09s" style countdown. */
    public static String remaining(LocalDateTime end) {
        long secs = Duration.between(LocalDateTime.now(), end).getSeconds();
        if (secs <= 0) return "ended";
        StringBuilder sb = new StringBuilder();    // StringBuilder: mutable, fast, not thread-safe
        if (secs >= 3600) sb.append(secs / 3600).append("h ");
        if (secs >= 60) sb.append(String.format("%02dm ", (secs % 3600) / 60));
        sb.append(String.format("%02ds", secs % 60));
        return sb.toString();
    }

    public static String line(char ch, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) sb.append(ch);
        return sb.toString();
    }

    public static String isValidName(String name) {
        if(name.startsWith("Mrs.") || name.startsWith("Mr.")){
            name = name.substring(4);
        }
        isValidName(name);
        
        return name ;
    }
}
