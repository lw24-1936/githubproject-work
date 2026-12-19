package com.openradar.dashboard;

import com.openradar.common.PageResult;
import com.openradar.config.RadarProperties;
import com.openradar.ranking.RankingService;
import com.openradar.ranking.RankingType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {
    private final JdbcTemplate jdbc;
    private final RankingService rankings;
    private final RadarProperties properties;

    public DashboardService(JdbcTemplate jdbc, RankingService rankings, RadarProperties properties) {
        this.jdbc = jdbc;
        this.rankings = rankings;
        this.properties = properties;
    }

    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> rankingCards = new ArrayList<>();
        for (RankingType type : RankingType.values()) {
            PageResult<RankingService.RankingItem> page = rankings.list(type, null, null, null, null, 1, 1);
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("type", type.path());
            card.put("title", type.title());
            card.put("description", type.description());
            card.put("source", type.source());
            card.put("top", page.list().isEmpty() ? null : page.list().get(0));
            card.put("total", page.total());
            rankingCards.add(card);
        }
        result.put("rankings", rankingCards);
        result.put("repositoryCount", count("SELECT COUNT(*) FROM gh_repository WHERE data_status='ACTIVE'"));
        result.put("categoryCount", count("SELECT COUNT(*) FROM gh_category WHERE enabled=1"));
        result.put("historyCoveredRepositories",
                count("SELECT COUNT(DISTINCT repository_id) FROM gh_star_history_day WHERE coverage_status='COMPLETE'"));
        PageResult<RankingService.RankingItem> curated = rankings.list(
                RankingType.TRENDING_WEEKLY, "7D", null, null, null, 1, 8);
        if (curated.list().isEmpty()) {
            curated = rankings.list(RankingType.STAR_GROWTH, "7D", null, null, null, 1, 8);
        }
        result.put("curated", curated.list());
        result.put("generatedAt", LocalDateTime.now(ZoneOffset.UTC).atOffset(ZoneOffset.UTC)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        return result;
    }

    public Map<String, Object> dataStatus() {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long staleMinutes = properties.getCollector().getStaleAfterMinutes();
        for (RankingType type : RankingType.values()) {
            List<LocalDateTime> times = jdbc.query("""
                    SELECT MAX(calculated_at) FROM gh_ranking_snapshot WHERE ranking_type=?
                    """, (rs, row) -> rs.getObject(1, LocalDateTime.class), type.name());
            LocalDateTime latest = times.isEmpty() ? null : times.get(0);
            boolean stale = latest != null && Duration.between(latest, now).toMinutes() > staleMinutes;
            String coverage = latest == null ? "NONE" : stale ? "STALE" : "COMPLETE";
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", type.path());
            item.put("title", type.title());
            item.put("source", type.source());
            item.put("coverage", coverage);
            item.put("updatedAt", latest == null ? null : latest.atOffset(ZoneOffset.UTC).toString());
            item.put("stale", stale);
            item.put("notice", latest == null ? "该榜单正在建立数据集，请稍后再来"
                    : stale ? "当前展示最后一次有效结果，数据已超过新鲜度阈值"
                    : "数据已按当前统计口径完成计算");
            list.add(item);
        }
        result.put("rankings", list);
        result.put("generatedAt", now.atOffset(ZoneOffset.UTC).toString());
        return result;
    }

    public long cacheVersion() {
        Long value = jdbc.queryForObject("""
                SELECT UNIX_TIMESTAMP(GREATEST(
                    COALESCE((SELECT MAX(calculated_at) FROM gh_ranking_snapshot), '1970-01-01'),
                    COALESCE((SELECT MAX(updated_at) FROM gh_repository), '1970-01-01'),
                    COALESCE((SELECT MAX(fetched_at) FROM gh_trending_snapshot), '1970-01-01')
                ))
                """, Long.class);
        return value == null ? 0 : value;
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
