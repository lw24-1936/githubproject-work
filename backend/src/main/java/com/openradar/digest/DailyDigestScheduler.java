package com.openradar.digest;

import com.openradar.collector.task.TaskService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.daily-digest.enabled", havingValue = "true", matchIfMissing = true)
public class DailyDigestScheduler {
    private final TaskService tasks;

    public DailyDigestScheduler(TaskService tasks) {
        this.tasks = tasks;
    }

    @Scheduled(cron = "${app.daily-digest.cron:0 15 0 * * *}", zone = "${app.timezone:Asia/Shanghai}")
    public void publishDailyDigest() {
        tasks.scheduleIfAbsent("DAILY_DIGEST", Map.of());
    }
}

