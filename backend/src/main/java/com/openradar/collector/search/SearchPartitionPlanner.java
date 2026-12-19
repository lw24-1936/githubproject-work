package com.openradar.collector.search;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongBinaryOperator;

/**
 * GitHub Search exposes at most 1,000 results per query. These planners split
 * inclusive numeric/date windows until each leaf is safely paginatable. A leaf
 * that still exceeds 1,000 is explicitly incomplete instead of silently truncated.
 */
public final class SearchPartitionPlanner {
    private static final long SAFE_RESULT_LIMIT = 1000;

    private SearchPartitionPlanner() {}

    public static List<StarRange> planStars(long minStars, long maxStars, LongBinaryOperator counter) {
        if (minStars > maxStars || minStars < 0) {
            throw new IllegalArgumentException("Invalid inclusive Star range");
        }
        List<StarRange> leaves = new ArrayList<>();
        splitStars(minStars, maxStars, counter, leaves);
        return List.copyOf(leaves);
    }

    public static List<DateRange> planDates(LocalDate start, LocalDate end, Function<DateRange, Long> counter) {
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("Invalid inclusive date range");
        }
        List<DateRange> leaves = new ArrayList<>();
        splitDates(start, end, counter, leaves);
        return List.copyOf(leaves);
    }

    private static void splitStars(long min, long max, LongBinaryOperator counter, List<StarRange> output) {
        long total = counter.applyAsLong(min, max);
        if (total <= SAFE_RESULT_LIMIT || min == max) {
            output.add(new StarRange(min, max, total, total <= SAFE_RESULT_LIMIT));
            return;
        }
        long mid = min + (max - min) / 2;
        splitStars(min, mid, counter, output);
        splitStars(mid + 1, max, counter, output);
    }

    private static void splitDates(LocalDate start, LocalDate end,
                                   Function<DateRange, Long> counter, List<DateRange> output) {
        DateRange range = new DateRange(start, end);
        long total = counter.apply(range);
        if (total <= SAFE_RESULT_LIMIT || start.equals(end)) {
            output.add(new DateRange(start, end, total, total <= SAFE_RESULT_LIMIT));
            return;
        }
        long days = ChronoUnit.DAYS.between(start, end);
        LocalDate mid = start.plusDays(days / 2);
        splitDates(start, mid, counter, output);
        splitDates(mid.plusDays(1), end, counter, output);
    }

    public record StarRange(long min, long max, long total, boolean complete) {}
    public record DateRange(LocalDate start, LocalDate end, long total, boolean complete) {
        public DateRange(LocalDate start, LocalDate end) {
            this(start, end, -1, false);
        }
    }
}

