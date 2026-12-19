package com.openradar.api.adminapi;

import com.openradar.admin.AdminDashboardService;
import com.openradar.admin.SystemConfigService;
import com.openradar.collector.task.TaskService;
import com.openradar.common.ApiResponse;
import com.openradar.common.PageResult;
import com.openradar.repository.entity.CollectTaskEntity;
import com.openradar.repository.service.CategoryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final AdminDashboardService dashboard;
    private final TaskService tasks;
    private final CategoryService categories;
    private final SystemConfigService config;

    public AdminController(AdminDashboardService dashboard, TaskService tasks,
                           CategoryService categories, SystemConfigService config) {
        this.dashboard = dashboard;
        this.tasks = tasks;
        this.categories = categories;
        this.config = config;
    }

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview() {
        Map<String, Object> result = dashboard.overview();
        result.put("githubTokenConfigured", config.githubTokenConfigured());
        return ApiResponse.success(result);
    }

    @GetMapping("/tasks")
    public ApiResponse<PageResult<CollectTaskEntity>> tasks(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.success(tasks.list(type, status, page, pageSize));
    }

    @GetMapping("/tasks/{id}")
    public ApiResponse<Map<String, Object>> task(@PathVariable long id) {
        return ApiResponse.success(tasks.detail(id));
    }

    @PostMapping("/tasks/{id}/retry")
    public ApiResponse<CollectTaskEntity> retry(@PathVariable long id) {
        return ApiResponse.success(tasks.retry(id));
    }

    @PostMapping("/tasks/{id}/cancel")
    public ApiResponse<Void> cancel(@PathVariable long id) {
        tasks.cancel(id);
        return ApiResponse.success();
    }

    @PostMapping("/tasks/trigger")
    @SuppressWarnings("unchecked")
    public ApiResponse<CollectTaskEntity> trigger(@RequestBody Map<String, Object> request) {
        String type = request.get("type") == null ? null : request.get("type").toString();
        Map<String, Object> params = request.get("params") instanceof Map<?, ?> map
                ? (Map<String, Object>) map : Map.of();
        return ApiResponse.success(tasks.trigger(type, params));
    }

    @GetMapping("/task-logs")
    public ApiResponse<PageResult<Map<String, Object>>> logs(
            @RequestParam(required = false) String taskNo,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) Integer httpStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.success(tasks.logs(taskNo, level, stage, httpStatus, page, pageSize));
    }

    @GetMapping("/categories")
    public ApiResponse<List<Map<String, Object>>> categories() {
        return ApiResponse.success(categories.listCategories());
    }

    @PostMapping("/categories")
    public ApiResponse<Map<String, Object>> createCategory(@RequestBody Map<String, Object> request) {
        return ApiResponse.success(categories.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<Void> updateCategory(@PathVariable long id, @RequestBody Map<String, Object> request) {
        categories.updateCategory(id, request);
        return ApiResponse.success();
    }

    @GetMapping("/category-rules")
    public ApiResponse<List<Map<String, Object>>> rules() {
        return ApiResponse.success(categories.listRules());
    }

    @PostMapping("/category-rules")
    public ApiResponse<Map<String, Object>> createRule(@RequestBody Map<String, Object> request) {
        return ApiResponse.success(categories.createRule(request));
    }

    @PutMapping("/category-rules/{id}")
    public ApiResponse<Void> updateRule(@PathVariable long id, @RequestBody Map<String, Object> request) {
        categories.updateRule(id, request);
        return ApiResponse.success();
    }

    @DeleteMapping("/category-rules/{id}")
    public ApiResponse<Void> deleteRule(@PathVariable long id) {
        categories.deleteRule(id);
        return ApiResponse.success();
    }

    @PostMapping("/category-rules/recalculate")
    public ApiResponse<Map<String, Object>> recalculateCategories() {
        return ApiResponse.success(Map.of("affected", categories.recalculateAll()));
    }

    @PutMapping("/repositories/{id}/category")
    public ApiResponse<Void> manualCategory(@PathVariable long id,
                                            @RequestBody Map<String, Object> request) {
        categories.setManual(id, String.valueOf(request.get("categoryKey")));
        return ApiResponse.success();
    }

    @GetMapping("/config")
    public ApiResponse<List<Map<String, Object>>> config() {
        return ApiResponse.success(config.listMasked());
    }

    @PutMapping("/config")
    public ApiResponse<Map<String, Object>> updateConfig(@RequestBody Map<String, Object> values) {
        return ApiResponse.success(Map.of("updated", config.update(values)));
    }
}

