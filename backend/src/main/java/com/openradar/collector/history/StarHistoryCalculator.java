package com.openradar.collector.history;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class StarHistoryCalculator {
    private StarHistoryCalculator() {}

    public static GrowthResult windowGrowth(List<DailyStar> rows, LocalDate today, int days) {
        if (days <= 0) throw new IllegalArgumentException("Window must be positive");
        LocalDate start = today.minusDays(days - 1L);
        Map<LocalDate, DailyStar> byDate = new HashMap<>();
        for (DailyStar row : rows) {
            if (row.date().isBefore(start) || row.date().isAfter(today)) continue;
            byDate.put(row.date(), row);
        }
        long total = 0;
        boolean complete = true;
        int covered = 0;
        for (LocalDate date = start; !date.isAfter(today); date = date.plusDays(1)) {
            DailyStar row = byDate.get(date);
            if (row == null || !"COMPLETE".equalsIgnoreCase(row.coverage()) || row.count() == null || row.count() < 0) {
                complete = false;
            } else {
                total += row.count();
                covered++;
            }
        }
        return new GrowthResult(total, complete ? "COMPLETE" : "PARTIAL", covered, days, start, today);
    }

    public record DailyStar(LocalDate date, Integer count, String coverage) {}
    public record GrowthResult(long value, String coverage, int coveredDays, int requestedDays,
                               LocalDate start, LocalDate end) {}
}
