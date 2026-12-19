package com.openradar.api.publicapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.openradar.common.ApiResponse;
import com.openradar.common.CacheService;
import com.openradar.common.PageResult;
import com.openradar.ranking.RankingService;
import com.openradar.repository.service.RepositoryQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/repositories")
public class RepositoryController {
    private final RepositoryQueryService service;
    private final RankingService rankings;
    private final CacheService cache;

    public RepositoryController(RepositoryQueryService service, RankingService rankings, CacheService cache) {
        this.service = service;
        this.rankings = rankings;
        this.cache = cache;
    }

    @GetMapping("/search")
    public ApiResponse<PageResult<RepositoryQueryService.RepositorySummary>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String language,
            @RequestParam(defaultValue = "stars") String sort,
            @RequestParam(defaultValue = "false") boolean includeFork,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        String key = "search:v2:" + service.searchCacheVersion() + ":" + Integer.toHexString(String.valueOf(keyword).hashCode()) + ":"
                + category + ":" + language + ":" + sort + ":" + includeFork + ":" + includeArchived
                + ":" + page + ":" + pageSize;
        Optional<PageResult<RepositoryQueryService.RepositorySummary>> cached =
                cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        PageResult<RepositoryQueryService.RepositorySummary> result = service.search(
                keyword, category, language, sort, includeFork, includeArchived, page, pageSize);
        cache.put(key, result, Duration.ofMinutes(3));
        return ApiResponse.success(result);
    }

    @GetMapping("/languages")
    public ApiResponse<java.util.List<String>> languages() {
        return ApiResponse.success(rankings.availableLanguages());
    }

    @GetMapping("/{owner}/{repo}")
    public ApiResponse<RepositoryQueryService.RepositoryDetail> detail(
            @PathVariable String owner, @PathVariable String repo) {
        String key = "repo:detail:v2:" + service.repositoryCacheVersion(owner, repo) + ":" + owner + "/" + repo;
        Optional<RepositoryQueryService.RepositoryDetail> cached =
                cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        RepositoryQueryService.RepositoryDetail result = service.detail(owner, repo);
        cache.put(key, result, Duration.ofMinutes(10));
        return ApiResponse.success(result);
    }

    @GetMapping("/{owner}/{repo}/star-history")
    public ApiResponse<RepositoryQueryService.HistoryView> history(
            @PathVariable String owner, @PathVariable String repo,
            @RequestParam(defaultValue = "90d") String range,
            @RequestParam(defaultValue = "daily") String metric) {
        String key = "repo:history:v2:" + service.repositoryCacheVersion(owner, repo) + ":" + owner + "/" + repo + ":" + range + ":" + metric;
        Optional<RepositoryQueryService.HistoryView> cached =
                cache.get(key, new TypeReference<>() {});
        if (cached.isPresent()) return ApiResponse.success(cached.get());
        RepositoryQueryService.HistoryView result = service.history(owner, repo, range, metric);
        cache.put(key, result, Duration.ofMinutes(30));
        return ApiResponse.success(result);
    }
}

