package com.openradar.collector.task;

import com.openradar.common.TimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * An in-process async task cannot survive a process restart. Mark those tasks
 * failed so operators can retry them explicitly and no phantom RUNNING work
 * blocks the scheduler forever.
 */
@Component
public class TaskRecovery {
    private static final Logger log = LoggerFactory.getLogger(TaskRecovery.class);
    private final JdbcTemplate jdbc;

    public TaskRecovery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedTasks() {
        int updated = jdbc.update("""
                UPDATE gh_collect_task SET task_status='FAILED', finished_at=?,
                    error_message=COALESCE(error_message,'应用重启中断了采集任务，可人工重试')
                WHERE task_status IN ('PENDING','RUNNING')
                """, TimeUtil.utcNow());
        if (updated > 0) {
            log.warn("Marked {} interrupted collector task(s) as FAILED for explicit retry", updated);
        }
    }
}
