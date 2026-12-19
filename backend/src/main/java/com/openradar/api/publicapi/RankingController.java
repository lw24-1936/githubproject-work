package com.openradar.api.publicapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.openradar.common.ApiResponse;
import com.openradar.common.CacheService;
import com.openradar.common.PageResult;
import com.openradar.ranking.RankingService;
import com.openradar.ranking.RankingType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/rankings")
public class RankingController {
    private final RankingService service;
    private final CacheService cache;

    public RankingController(RankingService service, CacheService cache) {
        this.service = service;
        this.cache = cache;
    }

    @GetMapping("/meta")
    public ApiResponse<List<Map<String, Object>>> meta() {
        List<Map<String, Object>> meta = Arrays.stream(RankingType.values()).map(type -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", type.path());
            item.put("title", type.title());
            item.put("description", type.description());
            item.put("source", type.source());
            item.put("defaultPeriod", type.defaultPeriod());
            item.put("periods", type.periods());
            return item;
        }).toList();
        return ApiResponse.success(meta);
    }

    @GetMapping("/{type}")
    public ApiResponse<PageResult<RankingService.RankingItem>> list(
            @PathVariable String type,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        RankingType rankingType = RankingType.fromPath(type);
        String normalizedPeriod = rankingType.period(period);
        String key = "ranking:v2:" + service.cacheVersion(rankingType, normalizedPeriod) + ":" + type + ":" + normalizedPeriod + ":" + sanitize(category) + ":"
                + sanitize(language) + ":" + Integer.toHexString(String.valueOf(keyword).hashCode())
                + ":" + page + ":" + pageSize;
        Optional<PageResult<RankingService.RankingItem>> cached =
                cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        PageResult<RankingService.RankingItem> result = service.list(
                rankingType, normalizedPeriod, category, language, keyword, page, pageSize);
        cache.put(key, result, Duration.ofMinutes(6));
        return ApiResponse.success(result);
    }

    private String sanitize(String value) {
        return value == null ? "_" : value.replace(":", "_");
    }
}

