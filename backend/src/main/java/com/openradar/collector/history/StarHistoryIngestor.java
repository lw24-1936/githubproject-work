package com.openradar.collector.history;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.common.TimeUtil;
import com.openradar.config.RadarProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Component
public class StarHistoryIngestor {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RadarProperties properties;

    public StarHistoryIngestor(JdbcTemplate jdbc, ObjectMapper objectMapper, RadarProperties properties) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Transactional
    public IngestOutcome ingest(long repositoryId, List<Map<String, Object>> weeks) {
        boolean partial = false;
        int written = 0;
        LocalDateTime fetchedAt = TimeUtil.utcNow().withNano(0);
        for (Map<String, Object> week : weeks) {
            long timestamp = ((Number) week.get("week")).longValue();
            int total = week.get("total") instanceof Number n ? n.intValue() : 0;
            List<Integer> days = intList(week.get("days"));
            LocalDate start = Instant.ofEpochSecond(timestamp).atZone(ZoneOffset.UTC).toLocalDate();
            int sum = days.stream().mapToInt(Integer::intValue).sum();
            boolean completeWeek = days.size() == 7;
            boolean mismatch = sum != total || days.stream().anyMatch(v -> v < 0);
            String validation = mismatch ? "ABNORMAL" : completeWeek ? "COMPLETE" : "PARTIAL";
            String message = mismatch ? "weekly total does not equal the sum of valid daily values"
                    : completeWeek ? null : "days array did not contain seven entries";
            partial |= !"COMPLETE".equals(validation);
            try {
                String rawJson = objectMapper.writeValueAsString(week);
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(rawJson.getBytes(StandardCharsets.UTF_8)));
                jdbc.update("""
                        INSERT INTO gh_star_history_week(repository_id, week_timestamp, week_start_date,
                            total_stars, days_json, source_api_version, fetched_at, validation_status,
                            validation_message, response_sha256)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON DUPLICATE KEY UPDATE total_stars=VALUES(total_stars), days_json=VALUES(days_json),
                            source_api_version=VALUES(source_api_version), fetched_at=VALUES(fetched_at),
                            validation_status=VALUES(validation_status), validation_message=VALUES(validation_message),
                            response_sha256=VALUES(response_sha256)
                        """, repositoryId, timestamp, start, total, rawJson,
                        properties.getGithub().getApiVersion(), fetchedAt, validation, message, hash);
                for (int index = 0; index < days.size(); index++) {
                    LocalDate date = start.plusDays(index);
                    String dayCoverage = mismatch ? "ABNORMAL" : completeWeek ? "COMPLETE" : "PARTIAL";
                    jdbc.update("""
                            INSERT INTO gh_star_history_day(repository_id, star_date, star_count,
                                source_week_timestamp, coverage_status, fetched_at)
                            VALUES (?, ?, ?, ?, ?, ?)
                            ON DUPLICATE KEY UPDATE star_count=VALUES(star_count),
                                source_week_timestamp=VALUES(source_week_timestamp),
                                coverage_status=VALUES(coverage_status), fetched_at=VALUES(fetched_at)
                            """, repositoryId, date, days.get(index), timestamp, dayCoverage, fetchedAt);
                }
                written++;
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to store weekly Star history", ex);
            }
        }
        return new IngestOutcome(written, partial);
    }

    private List<Integer> intList(Object value) {
        if (!(value instanceof List<?> raw)) return List.of();
        return raw.stream().filter(Number.class::isInstance).map(v -> ((Number) v).intValue()).toList();
    }

    public record IngestOutcome(int written, boolean partial) {}
}
