package com.openradar.collector.search;

import com.openradar.collector.github.GithubApiClient;
import com.openradar.collector.task.TaskLogService;
import com.openradar.config.RadarProperties;
import com.openradar.repository.entity.RepositoryEntity;
import com.openradar.repository.service.RepositoryService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class SearchCollector {
    private final GithubApiClient github;
    private final RepositoryService repositories;
    private final RadarProperties properties;
    private final TaskLogService logs;

    public SearchCollector(GithubApiClient github, RepositoryService repositories,
                           RadarProperties properties, TaskLogService logs) {
        this.github = github;
        this.repositories = repositories;
        this.properties = properties;
        this.logs = logs;
    }

    public Outcome collectAllStars(long taskId, Map<String, Object> params) {
        long minStars = longValue(params.get("minStars"), properties.getCollector().getDefaultMinStars());
        boolean topOnly = boolValue(params.get("topOnly"), false);
        if (topOnly) {
            String query = "stars:>=" + minStars + " fork:false archived:false";
            int maxPages = Math.min(10, Math.max(1, intValue(params.get("maxPages"), 1)));
            return collectLeaf(taskId, query, "ALL_STARS", 1, maxPages);
        }
        long maxStars = longValue(params.get("maxStars"), 100_000_000L);
        AtomicLong probes = new AtomicLong();
        List<SearchPartitionPlanner.StarRange> leaves = SearchPartitionPlanner.planStars(
                minStars, maxStars, (min, max) -> {
                    probes.incrementAndGet();
                    String query = starQuery(min, max);
                    long total = totalCount(query);
                    logs.info(taskId, "PARTITION_PROBE", "stars:" + min + ".." + max + " total=" + total);
                    return total;
                });
        logs.info(taskId, "PARTITION_PLAN", "Generated " + leaves.size() + " safe leaves with "
                + probes.get() + " probes");
        Outcome outcome = new Outcome();
        for (SearchPartitionPlanner.StarRange leaf : leaves) {
            String query = starQuery(leaf.min(), leaf.max());
            Outcome part = collectLeaf(taskId, query, "ALL_STARS", 1, 10);
            outcome.merge(part);
            if (!leaf.complete()) {
                outcome.incompleteRanges++;
                logs.warn(taskId, "PARTITION_LIMIT", "stars:" + leaf.min() + ".." + leaf.max()
                        + " still has " + leaf.total() + " matches; retained stable Top 1000 only");
            }
        }
        return outcome;
    }

    public Outcome collectNewRepos(long taskId, Map<String, Object> params) {
        long minStars = longValue(params.get("minStars"), properties.getCollector().getNewRepoMinStars());
        int days = intValue(params.get("windowDays"), 30);
        if (days != 7 && days != 30 && days != 90) {
            throw new IllegalArgumentException("新项目榜窗口只允许 7、30 或 90 天");
        }
        LocalDate end = LocalDate.now(java.time.ZoneId.of(properties.getTimezone()));
        LocalDate start = end.minusDays(days - 1L);
        if (boolValue(params.get("topOnly"), false)) {
            // Operational bootstrap mode: collect a stable Top N without claiming
            // complete coverage for the date range.
            int maxPages = Math.min(10, Math.max(1, intValue(params.get("maxPages"), 1)));
            return collectLeaf(taskId, dateQuery(start, end, minStars), "NEW_REPOS", 1, maxPages);
        }
        List<SearchPartitionPlanner.DateRange> leaves = SearchPartitionPlanner.planDates(start, end, range -> {
            String query = dateQuery(range.start(), range.end(), minStars);
            long total = totalCount(query);
            logs.info(taskId, "PARTITION_PROBE", "created:" + range.start() + ".." + range.end()
                    + " total=" + total);
            return total;
        });
        Outcome outcome = new Outcome();
        for (SearchPartitionPlanner.DateRange leaf : leaves) {
            Outcome part = collectLeaf(taskId, dateQuery(leaf.start(), leaf.end(), minStars), "NEW_REPOS", 1, 10);
            outcome.merge(part);
            if (!leaf.complete()) {
                outcome.incompleteRanges++;
                logs.warn(taskId, "PARTITION_LIMIT", "Date leaf " + leaf.start() + ".." + leaf.end()
                        + " exceeded 1000 matches; retained stable Top 1000 only");
            }
        }
        return outcome;
    }

    private Outcome collectLeaf(long taskId, String query, String source, int baseRank, int maxPages) {
        long started = System.currentTimeMillis();
        Map<String, Object> first = github.searchRepositories(query, "stars", 1, 100);
        Outcome outcome = new Outcome();
        outcome.totalCount = longValue(first.get("total_count"), 0);
        int pages = (int) Math.min(maxPages, Math.max(1, (outcome.totalCount + 99) / 100));
        logs.info(taskId, "SEARCH", "query=" + query + " total=" + outcome.totalCount + " pages=" + pages);
        for (int page = 1; page <= pages; page++) {
            Map<String, Object> response = page == 1 ? first : github.searchRepositories(query, "stars", page, 100);
            List<Map<String, Object>> items = items(response);
            for (Map<String, Object> item : items) {
                try {
                    RepositoryEntity repo = repositories.upsertFromGithub(item, "SEARCH_" + source);
                    String priority = baseRank <= 200 ? "P0" : baseRank <= 1000 ? "P1" : "P2";
                    repositories.registerCandidate(repo.getId(), source, priority);
                    outcome.success++;
                    baseRank++;
                } catch (Exception ex) {
                    outcome.failed++;
                    logs.warn(taskId, "UPSERT", "Repository normalization failed: " + ex.getClass().getSimpleName());
                }
            }
        }
        long elapsed = System.currentTimeMillis() - started;
        logs.info(taskId, "PAGE_COMPLETE", query + " success=" + outcome.success + " failed="
                + outcome.failed + " durationMs=" + elapsed);
        return outcome;
    }

    private long totalCount(String query) {
        Map<String, Object> response = github.searchRepositories(query, "stars", 1, 1);
        return longValue(response.get("total_count"), 0);
    }

    private String starQuery(long min, long max) {
        String stars = min == max ? "stars:" + min : "stars:" + min + ".." + max;
        return stars + " fork:false archived:false";
    }

    private String dateQuery(LocalDate start, LocalDate end, long minStars) {
        String created = start.equals(end) ? "created:" + start : "created:" + start + ".." + end;
        return created + " stars:>=" + minStars + " fork:false archived:false";
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> response) {
        Object value = response.get("items");
        if (value instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) result.add((Map<String, Object>) map);
            }
            return result;
        }
        return List.of();
    }

    private long longValue(Object value, long fallback) {
        return value instanceof Number n ? n.longValue() : fallback;
    }

    private int intValue(Object value, int fallback) {
        return value instanceof Number n ? n.intValue() : fallback;
    }

    private boolean boolValue(Object value, boolean fallback) {
        return value instanceof Boolean b ? b : fallback;
    }

    public static class Outcome {
        public long totalCount;
        public int success;
        public int failed;
        public int incompleteRanges;

        public void merge(Outcome other) {
            totalCount += other.totalCount;
            success += other.success;
            failed += other.failed;
            incompleteRanges += other.incompleteRanges;
        }
    }
}

