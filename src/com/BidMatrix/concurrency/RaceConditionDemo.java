package com.BidMatrix.concurrency;

import java.util.ArrayList;
import java.util.List;

/** Admin demo: a deliberately BROKEN auction versus the synchronized fix. */
public class RaceConditionDemo {

    interface BidTarget {
        void place(String who, long amount);
        String result();
    }

    /** BROKEN: check-then-act without a lock. */
    static class UnsafeAuction implements BidTarget {
        private long highest = 30_000;
        private String highestBidder = "nobody";

        public void place(String who, long amount) {
            if (amount > highest) {      // CHECK: several threads can pass together
                pause();                 // (widens the window so the bug shows reliably)
                highest = amount;        // ACT: a lower bid may overwrite a higher one
                highestBidder = who;
            }
        }
        public String result() { return highestBidder + " @ Rs." + highest; }
    }

    /** FIXED with 'synchronized': check and act become one atomic step. */
    static class SafeAuction implements BidTarget {
        private long highest = 30_000;
        private String highestBidder = "nobody";

        public synchronized void place(String who, long amount) {
            if (amount > highest) {
                pause();
                highest = amount;
                highestBidder = who;
            }
        }
        public synchronized String result() { return highestBidder + " @ Rs." + highest; }
    }

    private static void pause() {
        try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static void race(String label, BidTarget target) throws InterruptedException {
        long[] amounts = {35_000, 31_000, 33_000, 32_000, 34_000};
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < amounts.length; i++) {
            final String who = "Bidder" + (i + 1);
            final long amount = amounts[i];
            threads.add(new Thread(() -> target.place(who, amount)));
        }
        threads.forEach(Thread::start);
        for (Thread t : threads) t.join();
        System.out.println("  " + label + " -> " + target.result() + "    (correct answer: Bidder1 @ Rs.35000)");
    }

    public static void run() throws InterruptedException {
        System.out.println("5 threads bid Rs.35000, 31000, 33000, 32000, 34000 at the same moment.");
        race("WITHOUT synchronized", new UnsafeAuction());
        race("WITH synchronized   ", new SafeAuction());
    }

    public static void main(String[] args) throws InterruptedException {
        run();
    }
}
