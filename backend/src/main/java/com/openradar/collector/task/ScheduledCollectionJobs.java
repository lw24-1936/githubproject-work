package com.openradar.collector.task;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.collector.scheduling-enabled", havingValue = "true")
public class ScheduledCollectionJobs {
    private final TaskService tasks;

    public ScheduledCollectionJobs(TaskService tasks) {
        this.tasks = tasks;
    }

    @Scheduled(cron = "0 10 */3 * * *", zone = "UTC")
    public void newReposAndTrending() {
        tasks.scheduleIfAbsent("NEW_REPOS_SEARCH", Map.of(
                "windowDays", 30, "topOnly", true, "maxPages", 2));
        tasks.scheduleIfAbsent("TRENDING_WEEKLY", Map.of());
    }

    @Scheduled(cron = "0 25 */6 * * *", zone = "UTC")
    public void metadataAndHistoryRotation() {
        tasks.scheduleIfAbsent("STAR_HISTORY", Map.of("limit", 30, "pages", 1));
    }

    @Scheduled(cron = "0 40 */6 * * *", zone = "UTC")
    public void rankingHourly() {
        tasks.scheduleIfAbsent("RANKING_RECALC", Map.of());
    }

    @Scheduled(cron = "0 5 2 * * *", zone = "UTC")
    public void allStarsDaily() {
        tasks.scheduleIfAbsent("ALL_STARS_SEARCH", Map.of(
                "topOnly", true, "maxPages", 2));
    }
}
