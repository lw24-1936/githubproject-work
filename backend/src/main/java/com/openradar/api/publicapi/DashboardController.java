package com.openradar.api.publicapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.openradar.common.ApiResponse;
import com.openradar.common.CacheService;
import com.openradar.dashboard.DashboardService;
import com.openradar.repository.service.CategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1")
public class DashboardController {
    private final DashboardService dashboard;
    private final CategoryService categories;
    private final CacheService cache;

    public DashboardController(DashboardService dashboard, CategoryService categories, CacheService cache) {
        this.dashboard = dashboard;
        this.categories = categories;
        this.cache = cache;
    }

    @GetMapping("/dashboard/overview")
    public ApiResponse<Map<String, Object>> overview() {
        String key = "dashboard:overview:v2:" + dashboard.cacheVersion();
        Optional<Map<String, Object>> cached = cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        Map<String, Object> value = dashboard.overview();
        cache.put(key, value, Duration.ofMinutes(5));
        return ApiResponse.success(value);
    }

    @GetMapping("/categories")
    public ApiResponse<List<Map<String, Object>>> categories() {
        String key = "categories:v1";
        Optional<List<Map<String, Object>>> cached = cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        List<Map<String, Object>> value = categories.listCategories();
        cache.put(key, value, Duration.ofHours(1));
        return ApiResponse.success(value);
    }

    @GetMapping("/system/data-status")
    public ApiResponse<Map<String, Object>> dataStatus() {
        String key = "system:data-status:v1";
        Optional<Map<String, Object>> cached = cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        Map<String, Object> value = dashboard.dataStatus();
        cache.put(key, value, Duration.ofMinutes(1));
        return ApiResponse.success(value);
    }
}
