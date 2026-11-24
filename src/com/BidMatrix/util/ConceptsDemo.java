package com.BidMatrix.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Small, runnable demonstrations of syllabus topics that do not need a place inside the auction logic. */
public final class ConceptsDemo {
    private ConceptsDemo() { }

    public static void run() {
        strings();
        wrappers();
        exceptions();
        collections();
    }

    public static void main(String[] args) {
        run();
    }

    private static void strings() {
        System.out.println("--- Strings ---");
        String a = "bid";
        String b = "bid";
        String c = new String("bid");
        System.out.println("a == b          : " + (a == b) + "   (same object from the string pool)");
        System.out.println("a == c          : " + (a == c) + "  (new String() makes a separate object)");
        System.out.println("a.equals(c)     : " + a.equals(c) + "   (equals compares the characters)");
        System.out.println("a == c.intern() : " + (a == c.intern()) + "   (intern() returns the pooled copy)");
        String s = "auction";
        s.toUpperCase();                                   // result thrown away: Strings are immutable
        System.out.println("after s.toUpperCase() without assigning: " + s);
        StringBuilder sb = new StringBuilder("Bid");        // mutable, not thread-safe, fast
        sb.append("Matrix").insert(0, ">> ").reverse();
        StringBuffer buf = new StringBuffer("safe");        // like StringBuilder but every method is synchronized
        buf.append(" for threads");
        System.out.println("StringBuilder: " + sb + " | StringBuffer: " + buf);
    }

    private static void wrappers() {
        System.out.println("--- Wrapper classes ---");
        Integer x = 127, y = 127, p = 1000, q = 1000;       // autoboxing int -> Integer
        System.out.println("127 == 127   : " + (x == y) + "  (small values are cached)");
        System.out.println("1000 == 1000 : " + (p == q) + " (different objects! use equals) equals=" + p.equals(q));
        int parsed = Integer.parseInt("42");
        long big = Long.parseLong("30000");
        System.out.println("parsed " + parsed + " and " + big + ", Integer.MAX_VALUE=" + Integer.MAX_VALUE);
    }

    private static void exceptions() {
        System.out.println("--- Exceptions ---");
        for (String input : new String[]{"12", "abc", null}) {
            try {
                System.out.println("  parse '" + input + "' -> " + Integer.parseInt(input.trim()));
            } catch (NumberFormatException | NullPointerException e) {        // multi-catch
                System.out.println("  parse '" + input + "' failed: " + e.getClass().getSimpleName());
            } finally {
                System.out.println("  (finally always runs)");
            }
        }
    }

    private static void collections() {
        System.out.println("--- Collections ---");
        List<Integer> bids = new ArrayList<>(Arrays.asList(31000, 30500, 32000, 30500));
        Collections.sort(bids);
        System.out.println("ArrayList sorted     : " + bids + "  max=" + Collections.max(bids));
        Collections.reverse(bids);
        System.out.println("reversed             : " + bids + "  frequency of 30500 = " + Collections.frequency(bids, 30500));
        System.out.println("HashSet (no dupes)   : " + new HashSet<>(bids));
        System.out.println("LinkedHashSet (order): " + new LinkedHashSet<>(bids));
        System.out.println("TreeSet (sorted)     : " + new TreeSet<>(bids));
        Map<String, Integer> hm = new HashMap<>();
        hm.put("Asha", 32000);
        hm.put("Ravi", 31000);
        System.out.println("HashMap              : " + hm + "  TreeMap(sorted keys): " + new TreeMap<>(hm));
        PriorityQueue<Integer> pq = new PriorityQueue<>(Comparator.reverseOrder());
        pq.addAll(bids);
        System.out.println("PriorityQueue (max first) poll -> " + pq.poll() + ", then " + pq.poll());
        Deque<String> recent = new ArrayDeque<>();
        recent.push("auction 1");
        recent.push("auction 2");
        System.out.println("Deque as stack, peek -> " + recent.peek());
        LinkedList<String> queue = new LinkedList<>(List.of("first", "second"));
        System.out.println("LinkedList as queue, poll -> " + queue.poll());
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(Arrays.asList("meera", "Asha", "karan"));
        System.out.println("TreeSet + Comparator : " + names);
    }
}
