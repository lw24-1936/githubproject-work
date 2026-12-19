package com.openradar.collector.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.common.BusinessException;
import com.openradar.common.PageResult;
import com.openradar.common.TimeUtil;
import com.openradar.repository.entity.CollectTaskEntity;
import com.openradar.repository.mapper.CollectTaskMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TaskService {
    public static final Set<String> TASK_TYPES = Set.of(
            "ALL_STARS_SEARCH", "NEW_REPOS_SEARCH", "TRENDING_WEEKLY", "STAR_HISTORY",
            "RANKING_RECALC", "DAILY_DIGEST");
    private final CollectTaskMapper mapper;
    private final TaskOrchestrator orchestrator;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    public TaskService(CollectTaskMapper mapper, TaskOrchestrator orchestrator,
                       ObjectMapper objectMapper, JdbcTemplate jdbc) {
        this.mapper = mapper;
        this.orchestrator = orchestrator;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
    }

    public CollectTaskEntity trigger(String type, Map<String, Object> params) {
        if (type == null || !TASK_TYPES.contains(type)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的采集任务类型");
        }
        Map<String, Object> safeParams = params == null ? Map.of() : params;
        CollectTaskEntity task = new CollectTaskEntity();
        task.setTaskNo("TASK-" + UUID.randomUUID().toString().substring(0, 18).toUpperCase());
        task.setTaskType(type);
        try {
            task.setTaskParams(objectMapper.writeValueAsString(safeParams));
        } catch (Exception ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "任务参数无法序列化");
        }
        task.setTaskStatus("PENDING");
        task.setPriority(100);
        task.setTotalCount(0);
        task.setSuccessCount(0);
        task.setFailedCount(0);
        task.setRetryCount(0);
        task.setScheduledAt(TimeUtil.utcNow());
        task.setCreatedAt(TimeUtil.utcNow());
        task.setUpdatedAt(TimeUtil.utcNow());
        mapper.insert(task);
        orchestrator.run(task.getId());
        return task;
    }

    public CollectTaskEntity retry(long id) {
        CollectTaskEntity task = mapper.selectById(id);
        if (task == null) throw new BusinessException(HttpStatus.NOT_FOUND, "任务不存在");
        if (!Set.of("FAILED", "PARTIAL_SUCCESS", "CANCELLED").contains(task.getTaskStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "只有失败、部分成功或已取消的任务可以重试");
        }
        task.setTaskStatus("PENDING");
        task.setRetryCount(task.getRetryCount() + 1);
        task.setSuccessCount(0);
        task.setFailedCount(0);
        task.setTotalCount(0);
        task.setErrorMessage(null);
        task.setStartedAt(null);
        task.setFinishedAt(null);
        task.setUpdatedAt(TimeUtil.utcNow());
        mapper.updateById(task);
        orchestrator.run(task.getId());
        return task;
    }

    public void cancel(long id) {
        CollectTaskEntity task = mapper.selectById(id);
        if (task == null) throw new BusinessException(HttpStatus.NOT_FOUND, "任务不存在");
        if (!"PENDING".equals(task.getTaskStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "运行中的任务不能直接取消，请等待当前请求结束");
        }
        task.setTaskStatus("CANCELLED");
        task.setFinishedAt(TimeUtil.utcNow());
        task.setUpdatedAt(TimeUtil.utcNow());
        mapper.updateById(task);
    }

    public PageResult<CollectTaskEntity> list(String type, String status, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        LambdaQueryWrapper<CollectTaskEntity> query = new LambdaQueryWrapper<CollectTaskEntity>()
                .eq(type != null && !type.isBlank(), CollectTaskEntity::getTaskType, type)
                .eq(status != null && !status.isBlank(), CollectTaskEntity::getTaskStatus, status)
                .orderByDesc(CollectTaskEntity::getCreatedAt);
        Long total = mapper.selectCount(query);
        List<CollectTaskEntity> list = mapper.selectList(query
                .last("LIMIT " + safeSize + " OFFSET " + ((safePage - 1) * safeSize)));
        return new PageResult<>(list, safePage, safeSize, total == null ? 0 : total);
    }

    public Map<String, Object> detail(long id) {
        CollectTaskEntity task = mapper.selectById(id);
        if (task == null) throw new BusinessException(HttpStatus.NOT_FOUND, "任务不存在");
        List<Map<String, Object>> logs = jdbc.queryForList("""
                SELECT id, log_level AS logLevel, stage, message, request_url AS requestUrl,
                       http_status AS httpStatus, duration_ms AS durationMs, created_at AS createdAt
                FROM gh_collect_task_log WHERE task_id=? ORDER BY id
                """, id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", task);
        try {
            result.put("params", task.getTaskParams() == null ? Map.of()
                    : objectMapper.readValue(task.getTaskParams(), new TypeReference<Map<String, Object>>() {}));
        } catch (Exception ignored) {
            result.put("params", Map.of());
        }
        result.put("logs", logs);
        return result;
    }

    public PageResult<Map<String, Object>> logs(String taskNo, String level, String stage,
                                                 Integer httpStatus, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (taskNo != null && !taskNo.isBlank()) {
            where.append(" AND t.task_no=? ");
            args.add(taskNo.trim());
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND l.log_level=? ");
            args.add(level.toUpperCase());
        }
        if (stage != null && !stage.isBlank()) {
            where.append(" AND l.stage=? ");
            args.add(stage.toUpperCase());
        }
        if (httpStatus != null) {
            where.append(" AND l.http_status=? ");
            args.add(httpStatus);
        }
        String from = " FROM gh_collect_task_log l JOIN gh_collect_task t ON t.id=l.task_id " + where;
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        java.util.List<Object> queryArgs = new java.util.ArrayList<>(args);
        queryArgs.add(safeSize);
        queryArgs.add((safePage - 1) * safeSize);
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT l.id, t.task_no AS taskNo, l.log_level AS logLevel, l.stage, l.message,
                       l.request_url AS requestUrl, l.http_status AS httpStatus,
                       l.duration_ms AS durationMs, l.created_at AS createdAt
                """ + from + " ORDER BY l.id DESC LIMIT ? OFFSET ?", queryArgs.toArray());
        return new PageResult<>(list, safePage, safeSize, total == null ? 0 : total);
    }

    public void scheduleIfAbsent(String type, Map<String, Object> params) {
        Long running = mapper.selectCount(new LambdaQueryWrapper<CollectTaskEntity>()
                .eq(CollectTaskEntity::getTaskType, type)
                .in(CollectTaskEntity::getTaskStatus, List.of("PENDING", "RUNNING")));
        if (running == null || running == 0) trigger(type, params);
    }
}

