package com.openradar.digest;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.config.RadarProperties;
import com.openradar.ranking.RankingService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class DailyDigestStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RadarProperties properties;

    public DailyDigestStore(JdbcTemplate jdbc, ObjectMapper objectMapper, RadarProperties properties) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Transactional
    public DailyDigestView replace(LocalDate digestDate, List<RankingService.RankingItem> items,
                                   LocalDateTime calculatedAt) {
        jdbc.update("""
                INSERT INTO gh_daily_digest(digest_date, period_key, status, item_count, calculated_at,
                    delivery_status, delivery_message, pushed_at)
                VALUES (?, '7D', 'READY', ?, ?, 'PENDING', NULL, NULL)
                ON DUPLICATE KEY UPDATE period_key='7D', status='READY', item_count=VALUES(item_count),
                    calculated_at=VALUES(calculated_at), delivery_status='PENDING',
                    delivery_message=NULL, pushed_at=NULL
                """, Date.valueOf(digestDate), items.size(), calculatedAt);
        Long digestId = findDigestId(digestDate);
        jdbc.update("DELETE FROM gh_daily_digest_item WHERE digest_id=?", digestId);
        List<Object[]> args = new ArrayList<>();
        for (RankingService.RankingItem item : items) {
            RankingService.RepositoryView repo = item.repository();
            args.add(new Object[]{digestId, repo.id(), item.rank(), repo.fullName(), repo.htmlUrl(),
                    repo.description(), repo.language(), repo.stars(), item.metric().value(),
                    topicsJson(repo.topics())});
        }
        if (!args.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO gh_daily_digest_item(digest_id, repository_id, rank_position, full_name,
                        html_url, description, primary_language, stars_count, growth_7d, topics_json)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, args);
        }
        return findByDate(digestDate).orElseThrow();
    }

    public Optional<DailyDigestView> findLatest() {
        List<Long> ids = jdbc.query("""
                SELECT id FROM gh_daily_digest
                WHERE status='READY' AND item_count > 0
                ORDER BY digest_date DESC LIMIT 1
                """, (rs, row) -> rs.getLong(1));
        return ids.isEmpty() ? Optional.empty() : Optional.of(load(ids.get(0)));
    }

    public Optional<DailyDigestView> findByDate(LocalDate date) {
        List<Long> ids = jdbc.query("SELECT id FROM gh_daily_digest WHERE digest_date=?",
                (rs, row) -> rs.getLong(1), Date.valueOf(date));
        return ids.isEmpty() ? Optional.empty() : Optional.of(load(ids.get(0)));
    }

    public void updateDelivery(long digestId, String status, String message, LocalDateTime pushedAt) {
        jdbc.update("""
                UPDATE gh_daily_digest SET delivery_status=?, delivery_message=?, pushed_at=? WHERE id=?
                """, status, truncate(message, 500), pushedAt, digestId);
    }

    public long digestId(LocalDate date) {
        return findDigestId(date);
    }

    private DailyDigestView load(long digestId) {
        List<DigestHeader> headers = jdbc.query("""
                SELECT digest_date, item_count, calculated_at, delivery_status
                FROM gh_daily_digest WHERE id=?
                """, (rs, row) -> new DigestHeader(rs.getDate("digest_date").toLocalDate(),
                rs.getInt("item_count"), rs.getObject("calculated_at", LocalDateTime.class),
                rs.getString("delivery_status")), digestId);
        if (headers.isEmpty()) throw new IllegalStateException("Daily digest disappeared");
        DigestHeader header = headers.get(0);
        List<DailyDigestView.Item> items = jdbc.query("""
                SELECT repository_id, rank_position, full_name, html_url, description,
                       primary_language, stars_count, growth_7d, topics_json
                FROM gh_daily_digest_item WHERE digest_id=? ORDER BY rank_position
                """, (rs, row) -> {
            String fullName = rs.getString("full_name");
            String language = rs.getString("primary_language");
            return new DailyDigestView.Item(rs.getInt("rank_position"), rs.getLong("repository_id"),
                    fullName, rs.getString("description"), rs.getString("html_url"), language,
                    rs.getLong("stars_count"), rs.getLong("growth_7d"), readTopics(rs.getString("topics_json")),
                    publicWebUrl() + "/repo/" + fullName);
        }, digestId);
        return new DailyDigestView(header.date().toString(), 7, "官方 Star History · 近 7 天新增",
                iso(header.calculatedAt()), header.itemCount(), header.deliveryStatus(), List.copyOf(items));
    }

    private Long findDigestId(LocalDate date) {
        return jdbc.queryForObject("SELECT id FROM gh_daily_digest WHERE digest_date=?",
                Long.class, Date.valueOf(date));
    }

    private String topicsJson(List<String> topics) {
        try {
            return objectMapper.writeValueAsString(topics == null ? List.of() : topics);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<String> readTopics(String value) {
        try {
            return objectMapper.readValue(value, new TypeReference<List<String>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String publicWebUrl() {
        String value = properties.getPublicWebUrl() == null ? "" : properties.getPublicWebUrl().trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String iso(LocalDateTime value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private record DigestHeader(LocalDate date, int itemCount, LocalDateTime calculatedAt,
                                String deliveryStatus) {}
}

