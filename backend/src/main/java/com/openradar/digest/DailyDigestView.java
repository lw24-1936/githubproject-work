package com.openradar.digest;

import java.util.List;

public record DailyDigestView(
        String digestDate,
        int periodDays,
        String periodLabel,
        String generatedAt,
        int itemCount,
        String deliveryStatus,
        List<Item> items
) {
    public record Item(
            int rank,
            long repositoryId,
            String fullName,
            String description,
            String htmlUrl,
            String language,
            long stars,
            long growth7d,
            List<String> topics,
            String openRadarUrl
    ) {
    }
}

