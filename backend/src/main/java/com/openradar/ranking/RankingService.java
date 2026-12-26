package com.openradar.ranking;

import com.openradar.common.BusinessException;
import com.openradar.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RankingService {
    private final JdbcTemplate jdbc;

    public RankingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<RankingItem> list(RankingType type, String requestedPeriod, String category,
                                        String language, String keyword, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String period = type.period(requestedPeriod);
        StringBuilder where = new StringBuilder("""
                WHERE s.ranking_type=? AND s.period_key=?
                  AND s.calculated_at=(
                    SELECT MAX(latest.calculated_at) FROM gh_ranking_snapshot latest
                    WHERE latest.ranking_type=? AND latest.period_key=?)
                """);
        List<Object> args = new ArrayList<>(Arrays.asList(type.name(), period, type.name(), period));
        if (category != null && !category.isBlank()) {
            where.append(" AND c.category_key=? ");
            args.add(category.trim());
        }
        if (language != null && !language.isBlank()) {
            where.append(" AND r.primary_language=? ");
            args.add(language.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (r.full_name LIKE ? OR r.description LIKE ?) ");
            String like = "%" + escapeLike(keyword.trim()) + "%";
            args.add(like);
            args.add(like);
        }
        String from = """
                FROM gh_ranking_snapshot s
                JOIN gh_repository r ON r.id=s.repository_id AND r.data_status='ACTIVE'
                LEFT JOIN gh_repo_category rc ON rc.repository_id=r.id
                LEFT JOIN gh_category c ON c.id=rc.category_id
                """ + where;
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(safeSize);
        queryArgs.add((safePage - 1) * safeSize);
        String sql = """
                SELECT s.rank_position, s.metric_value, s.metric_label, s.data_coverage,
                       s.calculated_at, r.id, r.github_repo_id, r.full_name, r.description,
                       r.html_url, r.primary_language, r.stars_count, r.forks_count,
                       r.github_created_at, r.github_updated_at, c.category_key, c.category_name,
                       COALESCE((SELECT GROUP_CONCAT(t.topic ORDER BY t.topic SEPARATOR ',')
                                 FROM gh_repo_topic t WHERE t.repository_id=r.id), '') topics
                """ + from + " ORDER BY s.rank_position LIMIT ? OFFSET ?";
        List<RankingItem> list = jdbc.query(sql, (rs, row) -> {
            long repoId = rs.getLong("id");
            RepositoryView repo = new RepositoryView(repoId, rs.getLong("github_repo_id"),
                    rs.getString("full_name"), rs.getString("description"), rs.getString("html_url"),
                    rs.getString("primary_language"), rs.getLong("stars_count"), rs.getLong("forks_count"),
                    split(rs.getString("topics")), iso(rs.getObject("github_created_at", LocalDateTime.class)),
                    iso(rs.getObject("github_updated_at", LocalDateTime.class)),
                    rs.getString("category_key"), rs.getString("category_name"));
            MetricView metric = new MetricView(rs.getLong("metric_value"), rs.getString("metric_label"));
            LocalDateTime updated = rs.getObject("calculated_at", LocalDateTime.class);
            return new RankingItem(rs.getInt("rank_position"), repo, metric, List.of(),
                    type.source(), rs.getString("data_coverage"), iso(updated));
        }, queryArgs.toArray());
        Map<Long, List<TrendPoint>> trends = trends(list.stream().map(i -> i.repository().id()).toList());
        List<RankingItem> enriched = list.stream().map(item -> new RankingItem(
                item.rank(), item.repository(), item.metric(),
                trends.getOrDefault(item.repository().id(), List.of()),
                item.dataSource(), item.dataCoverage(), item.updatedAt())).toList();
        return new PageResult<>(enriched, safePage, safeSize, total == null ? 0 : total);
    }

    /**
     * Lightweight lookup for the dashboard. It never counts or joins the full
     * ranking set and reads at most {@code limit} rows from one immutable batch.
     */
    public List<RankingItem> top(RankingType type, String requestedPeriod, int limit) {
        String period = type.period(requestedPeriod);
        LocalDateTime calculatedAt = latestCalculatedAt(type, period);
        if (calculatedAt == null) return List.of();
        int safeLimit = Math.min(100, Math.max(1, limit));
        String sql = """
                SELECT s.rank_position, s.metric_value, s.metric_label, s.data_coverage,
                       s.calculated_at, r.id, r.github_repo_id, r.full_name, r.description,
                       r.html_url, r.primary_language, r.stars_count, r.forks_count,
                       r.github_created_at, r.github_updated_at, c.category_key, c.category_name,
                       COALESCE((SELECT GROUP_CONCAT(t.topic ORDER BY t.topic SEPARATOR ',')
                                 FROM gh_repo_topic t WHERE t.repository_id=r.id), '') topics
                FROM gh_ranking_snapshot s
                JOIN gh_repository r ON r.id=s.repository_id AND r.data_status='ACTIVE'
                LEFT JOIN gh_repo_category rc ON rc.repository_id=r.id
                LEFT JOIN gh_category c ON c.id=rc.category_id
                WHERE s.ranking_type=? AND s.period_key=? AND s.calculated_at=?
                ORDER BY s.rank_position
                LIMIT ?
                """;
        List<RankingItem> list = jdbc.query(sql, (rs, row) -> {
            long repoId = rs.getLong("id");
            RepositoryView repo = new RepositoryView(repoId, rs.getLong("github_repo_id"),
                    rs.getString("full_name"), rs.getString("description"), rs.getString("html_url"),
                    rs.getString("primary_language"), rs.getLong("stars_count"), rs.getLong("forks_count"),
                    split(rs.getString("topics")), iso(rs.getObject("github_created_at", LocalDateTime.class)),
                    iso(rs.getObject("github_updated_at", LocalDateTime.class)),
                    rs.getString("category_key"), rs.getString("category_name"));
            MetricView metric = new MetricView(rs.getLong("metric_value"), rs.getString("metric_label"));
            return new RankingItem(rs.getInt("rank_position"), repo, metric, List.of(),
                    type.source(), rs.getString("data_coverage"),
                    iso(rs.getObject("calculated_at", LocalDateTime.class)));
        }, type.name(), period, calculatedAt, safeLimit);
        Map<Long, List<TrendPoint>> trends = trends(list.stream().map(i -> i.repository().id()).toList());
        return list.stream().map(item -> new RankingItem(
                item.rank(), item.repository(), item.metric(),
                trends.getOrDefault(item.repository().id(), List.of()),
                item.dataSource(), item.dataCoverage(), item.updatedAt())).toList();
    }

    public long countLatest(RankingType type, String requestedPeriod) {
        String period = type.period(requestedPeriod);
        LocalDateTime calculatedAt = latestCalculatedAt(type, period);
        if (calculatedAt == null) return 0;
        Long value = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gh_ranking_snapshot
                WHERE ranking_type=? AND period_key=? AND calculated_at=?
                """, Long.class, type.name(), period, calculatedAt);
        return value == null ? 0 : value;
    }

    private LocalDateTime latestCalculatedAt(RankingType type, String period) {
        List<LocalDateTime> values = jdbc.query("""
                SELECT MAX(calculated_at) FROM gh_ranking_snapshot
                WHERE ranking_type=? AND period_key=?
                """, (rs, row) -> rs.getObject(1, LocalDateTime.class), type.name(), period);
        return values.isEmpty() ? null : values.get(0);
    }

    public List<String> availableLanguages() {
        return jdbc.queryForList("""
                SELECT DISTINCT primary_language FROM gh_repository
                WHERE primary_language IS NOT NULL AND primary_language <> '' AND data_status='ACTIVE'
                ORDER BY primary_language
                """, String.class);
    }

    public long cacheVersion(RankingType type, String period) {
        Long value = jdbc.queryForObject("""
                SELECT UNIX_TIMESTAMP(COALESCE(MAX(calculated_at), '1970-01-01 00:00:00'))
                FROM gh_ranking_snapshot WHERE ranking_type=? AND period_key=?
                """, Long.class, type.name(), type.period(period));
        return value == null ? 0 : value;
    }

    private Map<Long, List<TrendPoint>> trends(List<Long> ids) {
        Map<Long, List<TrendPoint>> result = new LinkedHashMap<>();
        if (ids.isEmpty()) return result;
        String placeholders = String.join(",", ids.stream().map(ignored -> "?").toList());
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        List<Object> args = new ArrayList<>(ids);
        args.add(Date.valueOf(today.minusDays(6)));
        args.add(Date.valueOf(today));
        jdbc.query("SELECT repository_id, star_date, star_count FROM gh_star_history_day "
                        + "WHERE repository_id IN (" + placeholders + ") AND star_date BETWEEN ? AND ? "
                        + "AND coverage_status='COMPLETE' ORDER BY repository_id, star_date",
                rs -> {
                    long id = rs.getLong(1);
                    result.computeIfAbsent(id, ignored -> new ArrayList<>())
                            .add(new TrendPoint(rs.getDate(2).toLocalDate().toString(), rs.getLong(3)));
                }, args.toArray());
        return result;
    }

    private List<String> split(String value) {
        if (value == null || value.isBlank()) return List.of();
        return List.of(value.split(","));
    }

    private String iso(LocalDateTime value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public record RankingItem(int rank, RepositoryView repository, MetricView metric,
                              List<TrendPoint> trend, String dataSource, String dataCoverage,
                              String updatedAt) {}
    public record RepositoryView(long id, long githubId, String fullName, String description,
                                 String htmlUrl, String language, long stars, long forks,
                                 List<String> topics, String createdAt, String updatedAt,
                                 String categoryKey, String categoryName) {}
    public record MetricView(long value, String label) {}
    public record TrendPoint(String date, long value) {}
}
