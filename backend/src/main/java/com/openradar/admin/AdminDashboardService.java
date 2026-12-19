package com.openradar.admin;

import com.openradar.config.RadarProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AdminDashboardService {
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final RadarProperties properties;

    public AdminDashboardService(JdbcTemplate jdbc, StringRedisTemplate redis, RadarProperties properties) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.properties = properties;
    }

    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("repositoryCount", count("SELECT COUNT(*) FROM gh_repository WHERE data_status='ACTIVE'"));
        LocalDateTime localStart = java.time.LocalDate.now(ZoneId.of(properties.getTimezone()))
                .atStartOfDay();
        LocalDateTime utcStart = localStart.atZone(ZoneId.of(properties.getTimezone()))
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        result.put("todayUpdated", jdbc.queryForObject(
                "SELECT COUNT(*) FROM gh_repository WHERE updated_at >= ?", Long.class, utcStart));
        result.put("historyCovered", count("""
                SELECT COUNT(DISTINCT repository_id) FROM gh_star_history_day
                WHERE star_date >= DATE_SUB(CURRENT_DATE(), INTERVAL 30 DAY) AND coverage_status='COMPLETE'
                """));
        LocalDateTime trendingAt = jdbc.query("SELECT MAX(fetched_at) FROM gh_trending_snapshot WHERE parse_status='SUCCESS'",
                rs -> rs.next() ? rs.getObject(1, LocalDateTime.class) : null);
        result.put("trendingLastSuccessAt", trendingAt);
        Long taskTotal = jdbc.queryForObject(
                "SELECT COUNT(*) FROM gh_collect_task WHERE created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 24 HOUR)",
                Long.class);
        Long taskSuccess = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gh_collect_task
                WHERE created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 24 HOUR)
                  AND task_status IN ('SUCCESS','PARTIAL_SUCCESS')
                """, Long.class);
        result.put("taskSuccessRate24h", taskTotal == null || taskTotal == 0 ? null
                : Math.round((taskSuccess == null ? 0 : taskSuccess) * 1000.0 / taskTotal) / 1000.0);
        result.put("rateLimits", rateLimits());
        result.put("githubTokenConfigured", false);
        return result;
    }

    private Map<String, Object> rateLimits() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String bucket : java.util.List.of("search", "core", "web")) {
            try {
                Map<Object, Object> raw = redis.opsForHash().entries("github:ratelimit:" + bucket);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("remaining", parse(raw.get("remaining")));
                item.put("limit", parse(raw.get("limit")));
                item.put("resetAt", raw.get("resetAt"));
                result.put(bucket, item);
            } catch (Exception ignored) {
                Map<String, Object> unavailable = new LinkedHashMap<>();
                unavailable.put("remaining", null);
                unavailable.put("limit", null);
                unavailable.put("resetAt", null);
                result.put(bucket, unavailable);
            }
        }
        return result;
    }

    private Long parse(Object value) {
        try {
            return value == null ? null : Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}

