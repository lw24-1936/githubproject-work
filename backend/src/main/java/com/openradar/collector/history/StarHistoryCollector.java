package com.openradar.collector.history;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.collector.github.GithubApiClient;
import com.openradar.collector.github.GithubHttpException;
import com.openradar.collector.task.TaskLogService;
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
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Component
public class StarHistoryCollector {
    private final GithubApiClient github;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RadarProperties properties;
    private final TaskLogService logs;
    private final StarHistoryIngestor ingestor;

    public StarHistoryCollector(GithubApiClient github, JdbcTemplate jdbc, ObjectMapper objectMapper,
                                RadarProperties properties, TaskLogService logs, StarHistoryIngestor ingestor) {
        this.github = github;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.logs = logs;
        this.ingestor = ingestor;
    }

    public HistoryOutcome collect(long taskId, Map<String, Object> params) {
        List<Map<String, Object>> repos;
        if (params.get("repositoryId") instanceof Number number) {
            repos = jdbc.queryForList("""
                    SELECT r.id, r.full_name FROM gh_repository r WHERE r.id=?
                    """, number.longValue());
        } else {
            int limit = params.get("limit") instanceof Number n ? Math.min(200, n.intValue()) : 30;
            repos = jdbc.queryForList("""
                    SELECT r.id, r.full_name FROM gh_candidate_pool c
                    JOIN gh_repository r ON r.id=c.repository_id
                    WHERE c.enabled=1 AND (c.next_history_sync_at IS NULL OR c.next_history_sync_at <= UTC_TIMESTAMP())
                    ORDER BY FIELD(c.priority_level,'P0','P1','P2'), COALESCE(c.last_history_synced_at,'1970-01-01')
                    LIMIT ?
                    """, limit);
        }
        int pages = params.get("pages") instanceof Number n ? Math.max(1, Math.min(10, n.intValue())) : 2;
        HistoryOutcome outcome = new HistoryOutcome();
        outcome.totalCount = repos.size();
        for (Map<String, Object> repo : repos) {
            long id = ((Number) repo.get("id")).longValue();
            String fullName = String.valueOf(repo.get("full_name"));
            try {
                int fetched = 0;
                boolean partial = false;
                for (int page = 1; page <= pages; page++) {
                    List<Map<String, Object>> weeks = github.getStarHistory(fullName, page, 30);
                    if (weeks.isEmpty()) break;
                    fetched += weeks.size();
                    partial |= ingestor.ingest(id, weeks).partial();
                    if (weeks.size() < 30) break;
                }
                updateCandidate(id, partial ? "PARTIAL" : "COMPLETE");
                outcome.success++;
                outcome.weeks += fetched;
                logs.info(taskId, "HISTORY", fullName + " weeks=" + fetched + " status="
                        + (partial ? "PARTIAL" : "COMPLETE"));
            } catch (GithubHttpException ex) {
                String status = ex.getStatus() == 404 ? "NOT_FOUND_RECHECK" : "FAILED";
                updateCandidate(id, status);
                outcome.failed++;
                logs.error(taskId, "HISTORY", fullName + " HTTP " + ex.getStatus(),
                        new TaskLogService.HTTPResult("/repos/" + fullName + "/stargazers/history",
                                ex.getStatus(), 0));
            } catch (Exception ex) {
                updateCandidate(id, "FAILED");
                outcome.failed++;
                logs.warn(taskId, "HISTORY", fullName + ": " + ex.getClass().getSimpleName());
            }
        }
        return outcome;
    }

    private void updateCandidate(long repositoryId, String status) {
        List<String> priority = jdbc.query("SELECT priority_level FROM gh_candidate_pool WHERE repository_id=?",
                (rs, row) -> rs.getString(1), repositoryId);
        String level = priority.isEmpty() ? "P2" : priority.get(0);
        int days = switch (level) {
            case "P0" -> 1;
            case "P1" -> 3;
            default -> 7;
        };
        LocalDateTime now = TimeUtil.utcNow();
        jdbc.update("""
                UPDATE gh_candidate_pool SET last_history_synced_at=?, next_history_sync_at=?,
                    last_sync_status=? WHERE repository_id=?
                """, now, now.plusDays(days), status, repositoryId);
    }

    public static class HistoryOutcome {
        public int totalCount;
        public int success;
        public int failed;
        public int weeks;
    }
}

