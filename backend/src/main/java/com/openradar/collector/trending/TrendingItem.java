package com.openradar.collector.trending;

public record TrendingItem(
        int rankPosition,
        String fullName,
        String description,
        String language,
        Long totalStars,
        Long periodStars,
        String periodText,
        String parseStatus,
        String parseMessage
) {
}

