package com.openradar.ranking;

import com.openradar.collector.history.StarHistoryCalculator;
import com.openradar.common.TimeUtil;
import com.openradar.config.RadarProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Produces immutable ranking batches. Each type reads only its own fact family;
 * estimated snapshot deltas are intentionally never referenced here.
 */
@Service
public class RankingEngine {
    private final JdbcTemplate jdbc;
    private final RadarProperties properties;

    public RankingEngine(JdbcTemplate jdbc, RadarProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Transactional
    public Map<String, Integer> recalculateAll() {
        LocalDateTime calculatedAt = TimeUtil.utcNow().withNano(0);
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("ALL_STARS", recalculateAllStars(calculatedAt));
        int newRepos = 0;
        for (int days : List.of(7, 30, 90)) {
            newRepos += recalculateNewRepos(calculatedAt, days);
        }
        counts.put("NEW_REPOS", newRepos);
        counts.put("TRENDING_WEEKLY", recalculateTrending(calculatedAt));
        int growth = 0;
        for (int days : List.of(7, 30)) {
            growth += recalculateGrowth(calculatedAt, days);
        }
        counts.put("STAR_GROWTH", growth);
        jdbc.update("DELETE FROM gh_ranking_snapshot WHERE calculated_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL ? DAY)",
                properties.getCollector().getRankingRetentionDays());
        return counts;
    }

    private int recalculateAllStars(LocalDateTime at) {
        long minStars = propertyLong("collector.allStarsMinStars", properties.getCollector().getDefaultMinStars());
        return jdbc.update("""
                INSERT INTO gh_ranking_snapshot(ranking_type, period_key, category_id, repository_id,
                    rank_position, metric_value, metric_label, data_coverage, calculated_at)
                SELECT 'ALL_STARS', 'ALL', 0, id,
                    ROW_NUMBER() OVER (ORDER BY stars_count DESC, github_updated_at DESC, id),
                    stars_count, '当前累计 Star', 'COMPLETE', ?
                FROM gh_repository
                WHERE data_status='ACTIVE' AND is_fork=0 AND is_archived=0 AND is_disabled=0
                  AND stars_count >= ?
                """, at, minStars);
    }

    private int recalculateNewRepos(LocalDateTime at, int days) {
        LocalDate today = LocalDate.now(java.time.ZoneId.of(properties.getTimezone()));
        LocalDateTime cutoff = today.minusDays(days - 1L).atStartOfDay();
        return jdbc.update("""
                INSERT INTO gh_ranking_snapshot(ranking_type, period_key, category_id, repository_id,
                    rank_position, metric_value, metric_label, data_coverage, calculated_at)
                SELECT 'NEW_REPOS', ?, 0, id,
                    ROW_NUMBER() OVER (ORDER BY stars_count DESC, github_created_at DESC, id),
                    stars_count, ?, 'COMPLETE', ?
                FROM gh_repository
                WHERE data_status='ACTIVE' AND is_fork=0 AND is_archived=0 AND is_disabled=0
                  AND github_created_at >= ?
                """, days + "D", "当前累计 Star · 创建于最近 " + days + " 天", at, cutoff);
    }

    private int recalculateTrending(LocalDateTime at) {
        /*
         * One weekly capture may span language slices and a short request interval.
         * Deduplicate by repository and keep the strongest parsed weekly value from
         * the latest capture band. Rows without a parsed weekly value never enter.
         */
        return jdbc.update("""
                INSERT INTO gh_ranking_snapshot(ranking_type, period_key, category_id, repository_id,
                    rank_position, metric_value, metric_label, data_coverage, calculated_at)
                SELECT 'TRENDING_WEEKLY', '7D', 0, ranked.repository_id,
                    ROW_NUMBER() OVER (ORDER BY ranked.period_stars DESC, ranked.fetched_at DESC, ranked.repository_id),
                    ranked.period_stars, 'GitHub Trending · stars this week', 'COMPLETE', ?
                FROM (
                    SELECT t.repository_id, MAX(t.period_stars) period_stars, MAX(t.fetched_at) fetched_at
                    FROM gh_trending_snapshot t
                    WHERE t.period_type='WEEKLY' AND t.parse_status='SUCCESS'
                      AND t.period_stars IS NOT NULL
                      AND t.fetched_at >= DATE_SUB(
                          (SELECT MAX(x.fetched_at) FROM gh_trending_snapshot x
                           WHERE x.period_type='WEEKLY' AND x.parse_status='SUCCESS'),
                          INTERVAL 2 HOUR)
                    GROUP BY t.repository_id
                ) ranked
                JOIN gh_repository r ON r.id=ranked.repository_id AND r.data_status='ACTIVE'
                """, at);
    }

    private int recalculateGrowth(LocalDateTime at, int days) {
        LocalDate today = LocalDate.now(java.time.ZoneId.of(properties.getTimezone()));
        LocalDate start = today.minusDays(days - 1L);
        Map<Long, List<StarHistoryCalculator.DailyStar>> byRepo = new HashMap<>();
        jdbc.query("""
                SELECT repository_id, star_date, star_count, coverage_status
                FROM gh_star_history_day WHERE star_date BETWEEN ? AND ?
                ORDER BY repository_id, star_date
                """, rs -> {
            long id = rs.getLong("repository_id");
            byRepo.computeIfAbsent(id, ignored -> new ArrayList<>()).add(
                    new StarHistoryCalculator.DailyStar(rs.getDate("star_date").toLocalDate(),
                            rs.getInt("star_count"), rs.getString("coverage_status")));
        }, Date.valueOf(start), Date.valueOf(today));
        record GrowthRow(long repositoryId, long value) {}
        List<GrowthRow> ranked = byRepo.entrySet().stream()
                .map(entry -> {
                    StarHistoryCalculator.GrowthResult result =
                            StarHistoryCalculator.windowGrowth(entry.getValue(), today, days);
                    return new Object[]{entry.getKey(), result};
                })
                .filter(row -> ((StarHistoryCalculator.GrowthResult) row[1]).coverage().equals("COMPLETE"))
                .map(row -> new GrowthRow((Long) row[0],
                        ((StarHistoryCalculator.GrowthResult) row[1]).value()))
                .sorted(Comparator.comparingLong(GrowthRow::value).reversed()
                        .thenComparingLong(GrowthRow::repositoryId))
                .toList();
        List<Object[]> args = new ArrayList<>();
        for (int i = 0; i < ranked.size(); i++) {
            GrowthRow row = ranked.get(i);
            args.add(new Object[]{"STAR_GROWTH", days + "D", 0, row.repositoryId(), i + 1,
                    row.value(), "官方 Star History · 近 " + days + " 天新增", "COMPLETE", at});
        }
        if (!args.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO gh_ranking_snapshot(ranking_type, period_key, category_id, repository_id,
                        rank_position, metric_value, metric_label, data_coverage, calculated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, args);
        }
        return args.size();
    }

    private long propertyLong(String key, long fallback) {
        List<Long> values = jdbc.query("SELECT config_value FROM gh_system_config WHERE config_key=?",
                (rs, row) -> {
                    try { return Long.parseLong(rs.getString(1)); }
                    catch (Exception ignored) { return fallback; }
                }, key);
        return values.isEmpty() ? fallback : values.get(0);
    }
}

