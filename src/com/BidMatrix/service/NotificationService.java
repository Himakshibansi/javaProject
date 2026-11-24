package com.BidMatrix.service;

import com.BidMatrix.concurrency.BoundedBuffer;
import com.BidMatrix.dao.NotificationDao;
import com.BidMatrix.model.Notification;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Producers (BidService, AuctionService) call publish(). The NotificationWorker thread (consumer)
 * calls deliver(). Each user's inbox is a Queue (LinkedList): first in, first out.
 * Notifications are also persisted to MySQL via NotificationDao so they can be retrieved across terminals.
 */
public class NotificationService {
    private static final String LOG_FILE = "data/BidMatrix.log";

    private final BoundedBuffer<Notification> buffer = new BoundedBuffer<>(200);
    private final Map<Integer, Queue<String>> inboxes = new HashMap<>();
    private final NotificationDao notificationDao;

    public NotificationService() {
        this.notificationDao = new NotificationDao();
    }

    public NotificationService(NotificationDao notificationDao) {
        this.notificationDao = notificationDao;
    }

    public BoundedBuffer<Notification> getBuffer() { return buffer; }

    public void publish(int userId, String message) {
        if (userId == 0) return;
        try {
            buffer.put(new Notification(userId, message));   // may wait if the buffer is full
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Called only by the consumer thread. */
    public void deliver(Notification n) {
        synchronized (this) {
            inboxes.computeIfAbsent(n.getUserId(), id -> new LinkedList<>()).add(n.getMessage());
        }
        log("user#" + n.getUserId() + " <- " + n.getMessage());
        notificationDao.insert(n.getUserId(), n.getMessage());
    }

    public synchronized int count(int userId) {
        int dbCount = notificationDao.countUnread(userId);
        Queue<String> q = inboxes.get(userId);
        int memCount = (q == null ? 0 : q.size());
        return Math.max(dbCount, memCount);
    }

    /** Returns and removes all messages for this user. */
    public synchronized List<String> drain(int userId) {
        List<String> messages = new ArrayList<>();
        try {
            messages.addAll(notificationDao.findUnread(userId));
            notificationDao.markAllRead(userId);
        } catch (Exception e) {
            // fallback to memory
        }
        Queue<String> q = inboxes.get(userId);
        while (q != null && !q.isEmpty()) {
            String m = q.poll();
            if (!messages.contains(m)) {
                messages.add(m);
            }
        }
        return messages;
    }

    private synchronized void log(String line) {
        new File("data").mkdirs();
        try (PrintWriter out = new PrintWriter(new FileWriter(LOG_FILE, true))) {   // true = append
            out.println(LocalDateTime.now() + "  " + line);
        } catch (IOException e) {
            System.err.println("Could not write log: " + e.getMessage());
        }
    }
}
