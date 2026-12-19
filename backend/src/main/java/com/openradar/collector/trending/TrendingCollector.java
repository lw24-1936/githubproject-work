package com.openradar.collector.trending;

import com.openradar.collector.github.GithubApiClient;
import com.openradar.collector.task.TaskLogService;
import com.openradar.config.RadarProperties;
import com.openradar.repository.entity.RepositoryEntity;
import com.openradar.repository.service.RepositoryService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class TrendingCollector {
    private final GithubWebClient web;
    private final GithubApiClient github;
    private final TrendingParser parser;
    private final RepositoryService repositories;
    private final JdbcTemplate jdbc;
    private final RadarProperties properties;
    private final TaskLogService logs;

    public TrendingCollector(GithubWebClient web, GithubApiClient github, TrendingParser parser,
                             RepositoryService repositories, JdbcTemplate jdbc,
                             RadarProperties properties, TaskLogService logs) {
        this.web = web;
        this.github = github;
        this.parser = parser;
        this.repositories = repositories;
        this.jdbc = jdbc;
        this.properties = properties;
        this.logs = logs;
    }

    public TrendingOutcome collect(long taskId, Map<String, Object> params) {
        List<String> languages = languageSlices(params);
        TrendingOutcome outcome = new TrendingOutcome();
        for (String language : languages) {
            String html = web.fetchTrending(language);
            List<TrendingItem> items;
            try {
                items = parser.parse(html);
            } catch (TrendingParser.TrendingParseException ex) {
                logs.error(taskId, "PARSE", ex.getCode() + ": " + ex.getMessage(),
                        new TaskLogService.HTTPResult("/trending/" + language, 200, 0));
                outcome.failed++;
                outcome.parserFailures++;
                continue;
            }
            logs.info(taskId, "TRENDING", "slice=" + (language.isBlank() ? "all" : language)
                    + " rows=" + items.size());
            for (TrendingItem item : items) {
                outcome.totalCount++;
                if (item.fullName() == null) {
                    outcome.failed++;
                    continue;
                }
                try {
                    Map<String, Object> metadata = github.getRepository(item.fullName());
                    RepositoryEntity repo = repositories.upsertFromGithub(metadata, "TRENDING");
                    repositories.registerCandidate(repo.getId(), "TRENDING", "P0");
                    saveSnapshot(repo.getId(), language, item);
                    outcome.success++;
                } catch (Exception ex) {
                    outcome.failed++;
                    String detail = ex instanceof com.openradar.collector.github.GithubHttpException http
                            ? "GitHub HTTP " + http.getStatus() + ": " + http.getMessage()
                            : ex.getClass().getSimpleName();
                    logs.warn(taskId, "TRENDING_ITEM", item.fullName() + ": " + detail);
                }
            }
        }
        return outcome;
    }

    private void saveSnapshot(long repositoryId, String language, TrendingItem item) {
        java.time.LocalDateTime fetchedAt = com.openradar.common.TimeUtil.utcNow().withNano(0);
        String sourceUrl = properties.getGithub().getWebUrl() + "/trending"
                + (language.isBlank() ? "" : "/" + language) + "?since=weekly";
        jdbc.update("""
                INSERT INTO gh_trending_snapshot(repository_id, period_type, language_filter, period_stars,
                    total_stars, period_text, rank_position, source_url, fetched_at, parse_status, parse_message)
                VALUES (?, 'WEEKLY', ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE period_stars=VALUES(period_stars), total_stars=VALUES(total_stars),
                    period_text=VALUES(period_text), rank_position=VALUES(rank_position),
                    parse_status=VALUES(parse_status), parse_message=VALUES(parse_message)
                """, repositoryId, language, item.periodStars(), item.totalStars(), item.periodText(),
                item.rankPosition(), sourceUrl, fetchedAt, item.parseStatus(), item.parseMessage());
    }

    @SuppressWarnings("unchecked")
    private List<String> languageSlices(Map<String, Object> params) {
        Object value = params.get("languages");
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return properties.getCollector().getTrendingLanguages();
    }

    public static class TrendingOutcome {
        public int totalCount;
        public int success;
        public int failed;
        public int parserFailures;
    }
}

