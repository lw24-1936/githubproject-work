package com.openradar.collector.task;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.collector.github.GithubHttpException;
import com.openradar.collector.history.StarHistoryCollector;
import com.openradar.collector.search.SearchCollector;
import com.openradar.collector.trending.TrendingCollector;
import com.openradar.common.DistributedLock;
import com.openradar.common.TimeUtil;
import com.openradar.digest.DailyDigestService;
import com.openradar.ranking.RankingEngine;
import com.openradar.repository.entity.CollectTaskEntity;
import com.openradar.repository.mapper.CollectTaskMapper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

@Component
public class TaskOrchestrator {
    private final CollectTaskMapper mapper;
    private final SearchCollector search;
    private final TrendingCollector trending;
    private final StarHistoryCollector history;
    private final RankingEngine ranking;
    private final TaskLogService logs;
    private final ObjectMapper objectMapper;
    private final DistributedLock lock;
    private final DailyDigestService dailyDigest;

    public TaskOrchestrator(CollectTaskMapper mapper, SearchCollector search,
                            TrendingCollector trending, StarHistoryCollector history,
                            RankingEngine ranking, TaskLogService logs, ObjectMapper objectMapper,
                            DistributedLock lock, DailyDigestService dailyDigest) {
        this.mapper = mapper;
        this.search = search;
        this.trending = trending;
        this.history = history;
        this.ranking = ranking;
        this.logs = logs;
        this.objectMapper = objectMapper;
        this.lock = lock;
        this.dailyDigest = dailyDigest;
    }

    @Async
    public void run(long taskId) {
        CollectTaskEntity task = mapper.selectById(taskId);
        if (task == null || !"PENDING".equals(task.getTaskStatus())) return;
        try (DistributedLock.Lease ignored = lock.tryAcquire(task.getTaskType(), Duration.ofMinutes(30))) {
            if (ignored == null) {
                fail(task, "同一类型的采集任务正在其他实例执行");
                return;
            }
            task.setTaskStatus("RUNNING");
            task.setStartedAt(TimeUtil.utcNow());
            task.setUpdatedAt(TimeUtil.utcNow());
            mapper.updateById(task);
            Map<String, Object> params = task.getTaskParams() == null ? Map.of()
                    : objectMapper.readValue(task.getTaskParams(), new TypeReference<>() {});
            logs.info(taskId, "START", "taskType=" + task.getTaskType());
            switch (task.getTaskType()) {
                case "ALL_STARS_SEARCH" -> {
                    SearchCollector.Outcome result = search.collectAllStars(taskId, params);
                    finish(task, result.success, result.failed);
                }
                case "NEW_REPOS_SEARCH" -> {
                    SearchCollector.Outcome result = search.collectNewRepos(taskId, params);
                    finish(task, result.success, result.failed);
                }
                case "TRENDING_WEEKLY" -> {
                    TrendingCollector.TrendingOutcome result = trending.collect(taskId, params);
                    finish(task, result.success, result.failed + result.parserFailures);
                }
                case "STAR_HISTORY" -> {
                    StarHistoryCollector.HistoryOutcome result = history.collect(taskId, params);
                    finish(task, result.success, result.failed);
                }
                case "RANKING_RECALC" -> {
                    Map<String, Integer> counts = ranking.recalculateAll();
                    int total = counts.values().stream().mapToInt(Integer::intValue).sum();
                    finish(task, total, 0);
                    logs.info(taskId, "RANKING", counts.toString());
                }
                case "DAILY_DIGEST" -> {
                    boolean force = Boolean.TRUE.equals(params.get("force"));
                    DailyDigestService.DailyDigestOutcome result = dailyDigest.generateAndDeliver(force);
                    finish(task, result.itemCount(), result.failedCount());
                    logs.info(taskId, "DIGEST", "items=" + result.itemCount()
                            + " delivery=" + result.delivery().status()
                            + " message=" + logs.sanitize(result.delivery().message()));
                }
                default -> throw new IllegalArgumentException("Unknown task type");
            }
        } catch (GithubHttpException ex) {
            fail(task, "GitHub HTTP " + ex.getStatus() + ": " + ex.getMessage());
        } catch (Exception ex) {
            fail(task, logs.sanitize(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
        }
    }

    private void finish(CollectTaskEntity task, int success, int failed) {
        task.setTotalCount(success + failed);
        task.setSuccessCount(success);
        task.setFailedCount(failed);
        task.setTaskStatus(failed == 0 ? "SUCCESS" : success > 0 ? "PARTIAL_SUCCESS" : "FAILED");
        task.setFinishedAt(TimeUtil.utcNow());
        task.setUpdatedAt(TimeUtil.utcNow());
        mapper.updateById(task);
        logs.info(task.getId(), "FINISH", "status=" + task.getTaskStatus()
                + " success=" + success + " failed=" + failed);
    }

    private void fail(CollectTaskEntity task, String message) {
        task.setTaskStatus("FAILED");
        task.setErrorMessage(logs.sanitize(message));
        task.setFinishedAt(TimeUtil.utcNow());
        task.setUpdatedAt(TimeUtil.utcNow());
        mapper.updateById(task);
        logs.error(task.getId(), "FAILED", message, new TaskLogService.HTTPResult(null, null, 0));
    }
}

