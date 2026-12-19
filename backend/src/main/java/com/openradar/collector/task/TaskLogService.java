package com.openradar.collector.task;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class TaskLogService {
    private final JdbcTemplate jdbc;

    public TaskLogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void info(long taskId, String stage, String message) {
        log(taskId, "INFO", stage, message, null, null, null);
    }

    public void warn(long taskId, String stage, String message) {
        log(taskId, "WARN", stage, message, null, null, null);
    }

    public void error(long taskId, String stage, String message, HTTPResult http) {
        log(taskId, "ERROR", stage, sanitize(message), http.url(), http.status(), http.durationMs());
    }

    private void log(long taskId, String level, String stage, String message,
                     String url, Integer status, Long duration) {
        jdbc.update("""
                INSERT INTO gh_collect_task_log(task_id, log_level, stage, message, request_url, http_status, duration_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, taskId, level, stage, sanitize(message), stripQuery(url), status, duration);
    }

    public String sanitize(String message) {
        if (message == null) return null;
        return message.replaceAll("(?i)Bearer\\s+[A-Za-z0-9._-]+", "Bearer ***")
                .replaceAll("(?i)(authorization|cookie)\\s*[:=]\\s*[^,\\s]+", "$1=***");
    }

    private String stripQuery(String url) {
        if (url == null) return null;
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }

    public record HTTPResult(String url, Integer status, long durationMs) {}
}

