package com.bidsphere.concurrency;

import com.bidsphere.model.Notification;
import com.bidsphere.service.NotificationService;

/** The CONSUMER thread: takes notifications from the buffer and delivers them (inbox + log file). */
public class NotificationWorker implements Runnable {
    private final BoundedBuffer<Notification> buffer;
    private final NotificationService service;

    public NotificationWorker(BoundedBuffer<Notification> buffer, NotificationService service) {
        this.buffer = buffer;
        this.service = service;
    }

    @Override
    public void run() {
        try {
            while (true) {
                service.deliver(buffer.take());     // sleeps inside take() while there is nothing to do
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();     // shutdown signal from the app
        }
    }
}
