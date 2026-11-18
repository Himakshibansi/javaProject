package com.bidsphere.concurrency;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Classic PRODUCER-CONSUMER buffer, written with wait/notifyAll (a generic class).
 * Producers call put() (they wait when the buffer is full); consumers call take() (they wait when empty).
 */
public class BoundedBuffer<T> {
    private final Queue<T> queue = new ArrayDeque<>();
    private final int capacity;

    public BoundedBuffer(int capacity) { this.capacity = capacity; }

    public synchronized void put(T item) throws InterruptedException {
        while (queue.size() == capacity) {     // guarded block #1: wait while FULL
            wait();
        }
        queue.add(item);
        notifyAll();                           // wake consumers
    }

    public synchronized T take() throws InterruptedException {
        while (queue.isEmpty()) {              // guarded block #2: wait while EMPTY
            wait();
        }
        T item = queue.remove();
        notifyAll();                           // wake producers
        return item;
    }
}
