package com.openradar.repository.service;

import com.openradar.collector.history.StarHistoryCalculator;
import com.openradar.common.BusinessException;
import com.openradar.common.PageResult;
import com.openradar.common.TimeUtil;
import com.openradar.config.RadarProperties;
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
import java.util.Locale;
import java.util.Map;

@Service
public class RepositoryQueryService {
    private final JdbcTemplate jdbc;
    private final RadarProperties properties;

    public RepositoryQueryService(JdbcTemplate jdbc, RadarProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public PageResult<RepositorySummary> search(String keyword, String category, String language,
                                                String sort, boolean includeFork, boolean includeArchived,
                                                int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String order = switch (sort == null ? "stars" : sort.toLowerCase(Locale.ROOT)) {
            case "stars" -> "r.stars_count DESC, r.github_updated_at DESC";
            case "updated" -> "r.github_updated_at DESC, r.stars_count DESC";
            case "created" -> "r.github_created_at DESC, r.stars_count DESC";
            default -> throw new BusinessException(HttpStatus.BAD_REQUEST, "排序仅支持 stars/updated/created");
        };
        StringBuilder where = new StringBuilder(" WHERE r.data_status='ACTIVE' ");
        List<Object> args = new ArrayList<>();
        if (!includeFork) where.append(" AND r.is_fork=0 ");
        if (!includeArchived) where.append(" AND r.is_archived=0 ");
        if (!includeFork || !includeArchived) where.append(" AND r.is_disabled=0 ");
        if (category != null && !category.isBlank()) {
            where.append(" AND c.category_key=? ");
            args.add(category.trim());
        }
        if (language != null && !language.isBlank()) {
            where.append(" AND r.primary_language=? ");
            args.add(language.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            if (keyword.length() > 100) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "搜索关键词不能超过 100 个字符");
            }
            String like = "%" + keyword.trim().replace("\\", "\\\\").replace("%", "\\%")
                    .replace("_", "\\_") + "%";
            where.append(" AND (r.full_name LIKE ? OR r.owner_name LIKE ? OR r.description LIKE ?) ");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        String from = """
                FROM gh_repository r
                LEFT JOIN gh_repo_category rc ON rc.repository_id=r.id
                LEFT JOIN gh_category c ON c.id=rc.category_id
                """ + where;
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(safeSize);
        queryArgs.add((safePage - 1) * safeSize);
        String sql = """
                SELECT r.id, r.full_name, r.description, r.html_url, r.primary_language,
                       r.stars_count, r.forks_count, r.github_created_at, r.github_updated_at,
                       r.is_fork, r.is_archived, c.category_key, c.category_name,
                       COALESCE((SELECT GROUP_CONCAT(t.topic ORDER BY t.topic SEPARATOR ',')
                                 FROM gh_repo_topic t WHERE t.repository_id=r.id), '') topics
                """ + from + " ORDER BY " + order + " LIMIT ? OFFSET ?";
        List<RepositorySummary> list = jdbc.query(sql, (rs, row) -> new RepositorySummary(
                rs.getLong("id"), rs.getString("full_name"), rs.getString("description"),
                rs.getString("html_url"), rs.getString("primary_language"), rs.getLong("stars_count"),
                rs.getLong("forks_count"), iso(rs.getObject("github_created_at", LocalDateTime.class)),
                iso(rs.getObject("github_updated_at", LocalDateTime.class)), rs.getBoolean("is_fork"),
                rs.getBoolean("is_archived"), rs.getString("category_key"), rs.getString("category_name"),
                split(rs.getString("topics"))), queryArgs.toArray());
        return new PageResult<>(list, safePage, safeSize, total == null ? 0 : total);
    }

    public long searchCacheVersion() {
        Long value = jdbc.queryForObject("""
                SELECT UNIX_TIMESTAMP(COALESCE(MAX(updated_at), '1970-01-01 00:00:00')) FROM gh_repository
                """, Long.class);
        return value == null ? 0 : value;
    }

    public long repositoryCacheVersion(String owner, String repo) {
        List<Long> values = jdbc.query("""
                SELECT UNIX_TIMESTAMP(GREATEST(
                    COALESCE(r.updated_at, '1970-01-01'),
                    COALESCE(r.last_metadata_synced_at, '1970-01-01'),
                    COALESCE((SELECT MAX(fetched_at) FROM gh_star_history_day d WHERE d.repository_id=r.id), '1970-01-01'),
                    COALESCE((SELECT MAX(calculated_at) FROM gh_ranking_snapshot s WHERE s.repository_id=r.id), '1970-01-01')
                ))
                FROM gh_repository r WHERE r.full_name=? LIMIT 1
                """, (rs, row) -> rs.getLong(1), owner + "/" + repo);
        return values.isEmpty() ? 0 : values.get(0);
    }

    public RepositoryDetail detail(String owner, String repo) {
        String fullName = owner + "/" + repo;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.*, c.category_key, c.category_name,
                       COALESCE((SELECT GROUP_CONCAT(t.topic ORDER BY t.topic SEPARATOR ',')
                                 FROM gh_repo_topic t WHERE t.repository_id=r.id), '') topics
                FROM gh_repository r
                LEFT JOIN gh_repo_category rc ON rc.repository_id=r.id
                LEFT JOIN gh_category c ON c.id=rc.category_id
                WHERE r.full_name=? AND r.data_status<>'DELETED' LIMIT 1
                """, fullName);
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "项目尚未被平台收录");
        }
        Map<String, Object> row = rows.get(0);
        long id = number(row.get("id"));
        LocalDate today = LocalDate.now(ZoneId.of(properties.getTimezone()));
        List<StarHistoryCalculator.DailyStar> days = dailyRows(id, today.minusDays(29), today);
        StarHistoryCalculator.GrowthResult seven = StarHistoryCalculator.windowGrowth(days, today, 7);
        StarHistoryCalculator.GrowthResult thirty = StarHistoryCalculator.windowGrowth(days, today, 30);
        List<RankingAppearance> rankings = jdbc.query("""
                SELECT ranking_type, period_key, rank_position, metric_value, calculated_at
                FROM gh_ranking_snapshot s
                WHERE s.repository_id=? AND s.calculated_at=(
                    SELECT MAX(x.calculated_at) FROM gh_ranking_snapshot x
                    WHERE x.ranking_type=s.ranking_type AND x.period_key=s.period_key)
                ORDER BY s.calculated_at DESC LIMIT 12
                """, (rs, n) -> new RankingAppearance(rs.getString("ranking_type"),
                rs.getString("period_key"), rs.getInt("rank_position"), rs.getLong("metric_value"),
                iso(rs.getObject("calculated_at", LocalDateTime.class))), id);
        return new RepositoryDetail(id, number(row.get("github_repo_id")), fullName,
                string(row.get("description")), string(row.get("html_url")), string(row.get("homepage")),
                string(row.get("primary_language")), number(row.get("stars_count")),
                number(row.get("forks_count")), number(row.get("open_issues_count")),
                string(row.get("license_spdx")), iso(date(row.get("github_created_at"))),
                iso(date(row.get("github_updated_at"))), iso(date(row.get("last_metadata_synced_at"))),
                string(row.get("category_key")), string(row.get("category_name")),
                split(string(row.get("topics"))), new OfficialGrowth(seven.value(), seven.coverage()),
                new OfficialGrowth(thirty.value(), thirty.coverage()), rankings);
    }

    public HistoryView history(String owner, String repo, String range, String metric) {
        RepositoryDetail detail = detail(owner, repo);
        String normalizedRange = range == null ? "90d" : range.toLowerCase(Locale.ROOT);
        int days = switch (normalizedRange) {
            case "30d" -> 30;
            case "90d" -> 90;
            case "180d" -> 180;
            case "all" -> -1;
            default -> throw new BusinessException(HttpStatus.BAD_REQUEST, "range 仅支持 30d/90d/180d/all");
        };
        String normalizedMetric = metric == null ? "daily" : metric.toLowerCase(Locale.ROOT);
        if (!normalizedMetric.equals("daily") && !normalizedMetric.equals("cumulative")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "metric 仅支持 daily/cumulative");
        }
        LocalDate today = LocalDate.now(ZoneId.of(properties.getTimezone()));
        LocalDate requestedStart = days < 0 ? LocalDate.of(1970, 1, 1) : today.minusDays(days - 1L);
        List<HistoryRow> rows = jdbc.query("""
                SELECT star_date, star_count, coverage_status, fetched_at
                FROM gh_star_history_day WHERE repository_id=? AND star_date BETWEEN ? AND ?
                ORDER BY star_date
                """, (rs, row) -> new HistoryRow(rs.getDate("star_date").toLocalDate(),
                rs.getInt("star_count"), rs.getString("coverage_status"),
                rs.getObject("fetched_at", LocalDateTime.class)), detail.id(),
                Date.valueOf(requestedStart), Date.valueOf(today));
        String coverage = coverage(rows, requestedStart, today, days < 0);
        long sumWindow = rows.stream().filter(r -> "COMPLETE".equals(r.coverage()))
                .mapToLong(HistoryRow::count).sum();
        long baseline = detail.stars() - sumWindow;
        List<HistoryPoint> points = new ArrayList<>();
        long cumulative = baseline;
        for (HistoryRow row : rows) {
            if (!"COMPLETE".equals(row.coverage())) continue;
            cumulative += row.count();
            points.add(new HistoryPoint(row.date().toString(), row.count(),
                    normalizedMetric.equals("cumulative") ? cumulative : null));
        }
        LocalDateTime fetchedAt = rows.stream().map(HistoryRow::fetchedAt)
                .filter(java.util.Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
        String notice = coverage.equals("COMPLETE")
                ? "日增量来自 GitHub 官方 Star History，缺失日期不会补零。"
                : "历史覆盖不完整；图表仅绘制官方返回且校验通过的日期。";
        return new HistoryView(normalizedRange, normalizedMetric, coverage, "STAR_HISTORY",
                iso(fetchedAt), notice, points);
    }

    private List<StarHistoryCalculator.DailyStar> dailyRows(long id, LocalDate start, LocalDate end) {
        return jdbc.query("""
                SELECT star_date, star_count, coverage_status FROM gh_star_history_day
                WHERE repository_id=? AND star_date BETWEEN ? AND ? ORDER BY star_date
                """, (rs, row) -> new StarHistoryCalculator.DailyStar(rs.getDate(1).toLocalDate(),
                rs.getInt(2), rs.getString(3)), id, Date.valueOf(start), Date.valueOf(end));
    }

    private String coverage(List<HistoryRow> rows, LocalDate start, LocalDate end, boolean all) {
        if (rows.isEmpty()) return "NONE";
        Map<LocalDate, HistoryRow> byDate = new LinkedHashMap<>();
        for (HistoryRow row : rows) byDate.put(row.date(), row);
        LocalDate effectiveStart = all ? rows.get(0).date() : start;
        for (LocalDate date = effectiveStart; !date.isAfter(end); date = date.plusDays(1)) {
            HistoryRow row = byDate.get(date);
            if (row == null || !"COMPLETE".equals(row.coverage())) return "PARTIAL";
        }
        return "COMPLETE";
    }

    private long number(Object value) { return value instanceof Number n ? n.longValue() : 0; }
    private String string(Object value) { return value == null ? null : value.toString(); }
    private LocalDateTime date(Object value) {
        return value instanceof java.sql.Timestamp timestamp ? timestamp.toLocalDateTime()
                : value instanceof LocalDateTime time ? time : null;
    }
    private String iso(LocalDateTime value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
    private List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value.split(","));
    }

    public record RepositorySummary(long id, String fullName, String description, String htmlUrl,
                                    String language, long stars, long forks, String createdAt,
                                    String updatedAt, boolean fork, boolean archived,
                                    String categoryKey, String categoryName, List<String> topics) {}
    public record RepositoryDetail(long id, long githubId, String fullName, String description,
                                   String htmlUrl, String homepage, String language, long stars,
                                   long forks, long openIssues, String license, String createdAt,
                                   String updatedAt, String metadataSyncedAt, String categoryKey,
                                   String categoryName, List<String> topics, OfficialGrowth growth7d,
                                   OfficialGrowth growth30d, List<RankingAppearance> rankings) {}
    public record OfficialGrowth(long value, String coverage) {}
    public record RankingAppearance(String type, String period, int rank, long metricValue,
                                    String calculatedAt) {}
    public record HistoryView(String range, String metric, String coverage, String dataSource,
                              String updatedAt, String notice, List<HistoryPoint> points) {}
    public record HistoryPoint(String date, long daily, Long cumulative) {}
    private record HistoryRow(LocalDate date, int count, String coverage, LocalDateTime fetchedAt) {}
}

