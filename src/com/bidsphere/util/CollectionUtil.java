package com.bidsphere.util;

import java.util.Collection;
import java.util.Optional;

/** Generic utility methods with bounded types and wildcards. */
public final class CollectionUtil {
    private CollectionUtil() { }

    /** Bounded generic method: T must be comparable with itself (or a supertype). */
    public static <T extends Comparable<? super T>> Optional<T> max(Collection<? extends T> items) {
        T best = null;
        for (T item : items) {
            if (best == null || item.compareTo(best) > 0) best = item;
        }
        return Optional.ofNullable(best);
    }

    /** Wildcard: reads from any collection of Numbers (Integer, Long, ...). */
    public static double sum(Collection<? extends Number> numbers) {
        double total = 0;
        for (Number n : numbers) total += n.doubleValue();
        return total;
    }
}
