package com.openradar.ranking;

import com.openradar.common.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.List;

public enum RankingType {
    ALL_STARS("all-stars", "收藏总榜", "当前累计 Star 降序", "GITHUB_SEARCH", "ALL",
            List.of("ALL")),
    NEW_REPOS("new-repos", "新项目榜", "时间窗口内创建的仓库按当前累计 Star 降序", "GITHUB_SEARCH", "30D",
            List.of("7D", "30D", "90D")),
    TRENDING_WEEKLY("trending-weekly", "一周热度榜", "GitHub Trending 页面展示的 stars this week 降序", "TRENDING", "7D",
            List.of("7D")),
    STAR_GROWTH("star-growth", "真实增长榜", "官方 Star History 日增量在窗口内求和后降序", "STAR_HISTORY", "7D",
            List.of("7D", "30D"));

    private final String path;
    private final String title;
    private final String description;
    private final String source;
    private final String defaultPeriod;
    private final List<String> periods;

    RankingType(String path, String title, String description, String source,
                String defaultPeriod, List<String> periods) {
        this.path = path;
        this.title = title;
        this.description = description;
        this.source = source;
        this.defaultPeriod = defaultPeriod;
        this.periods = periods;
    }

    public static RankingType fromPath(String path) {
        for (RankingType type : values()) {
            if (type.path.equals(path)) return type;
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的榜单类型");
    }

    public String period(String supplied) {
        String period = supplied == null || supplied.isBlank() ? defaultPeriod : supplied.toUpperCase();
        if (!periods.contains(period)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "该榜单不支持此时间范围");
        }
        return period;
    }

    public String path() { return path; }
    public String title() { return title; }
    public String description() { return description; }
    public String source() { return source; }
    public String defaultPeriod() { return defaultPeriod; }
    public List<String> periods() { return periods; }
}

