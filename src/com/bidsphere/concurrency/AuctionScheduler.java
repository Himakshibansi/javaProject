package com.bidsphere.concurrency;

import java.util.PriorityQueue;

/**
 * ONE background thread that runs timed jobs ("start auction 7 at 14:00", "close auction 7 at 14:30").
 * A PriorityQueue keeps the earliest job first. When nothing is due the thread SLEEPS with
 * wait(timeout) until the earliest job's time (or until a new, earlier job is scheduled).
 * There is no loop that keeps checking the clock, so no busy waiting.
 */
public class AuctionScheduler implements Runnable {

    /** A timed job. Comparable so the PriorityQueue can order jobs by due time. */
    private static class Job implements Comparable<Job> {
        final long dueMillis;
        final String label;
        final Runnable action;

        Job(long dueMillis, String label, Runnable action) {
            this.dueMillis = dueMillis;
            this.label = label;
            this.action = action;
        }

        @Override
        public int compareTo(Job other) { return Long.compare(dueMillis, other.dueMillis); }
    }

    private final PriorityQueue<Job> queue = new PriorityQueue<>();
    private boolean stopped = false;

    public synchronized void schedule(long dueMillis, String label, Runnable action) {
        queue.add(new Job(dueMillis, label, action));
        notifyAll();      // the scheduler thread may need to wake up earlier than planned
    }

    public synchronized void stop() {
        stopped = true;
        notifyAll();
    }

    @Override
    public void run() {
        while (true) {
            Job job;
            synchronized (this) {                     // synchronized BLOCK (only the queue work is locked)
                try {
                    while (!stopped && (queue.isEmpty() || queue.peek().dueMillis > System.currentTimeMillis())) {
                        long wait = queue.isEmpty() ? 0 : queue.peek().dueMillis - System.currentTimeMillis();
                        wait(wait);                   // wait(0) = until notified
                    }
                } catch (InterruptedException e) {
                    return;
                }
                if (stopped) return;
                job = queue.poll();
            }
            try {
                job.action.run();                     // run OUTSIDE the lock so schedule() is never blocked
            } catch (RuntimeException e) {
                System.err.println("[Scheduler] job '" + job.label + "' failed: " + e.getMessage());
            }
        }
    }
}
