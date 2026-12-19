package com.openradar.digest;

import com.openradar.common.PageResult;
import com.openradar.common.TimeUtil;
import com.openradar.config.RadarProperties;
import com.openradar.ranking.RankingEngine;
import com.openradar.ranking.RankingService;
import com.openradar.ranking.RankingType;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

@Service
public class DailyDigestService {
    private final DailyDigestStore store;
    private final RankingEngine rankingEngine;
    private final RankingService rankings;
    private final DailyDigestWebhookClient webhook;
    private final RadarProperties properties;

    public DailyDigestService(DailyDigestStore store, RankingEngine rankingEngine,
                              RankingService rankings, DailyDigestWebhookClient webhook,
                              RadarProperties properties) {
        this.store = store;
        this.rankingEngine = rankingEngine;
        this.rankings = rankings;
        this.webhook = webhook;
        this.properties = properties;
    }

    public Optional<DailyDigestView> latest() {
        return store.findLatest();
    }

    public Optional<DailyDigestView> byDate(LocalDate date) {
        return store.findByDate(date);
    }

    public DailyDigestOutcome generateAndDeliver(boolean force) {
        LocalDate digestDate = LocalDate.now(ZoneId.of(properties.getTimezone()));
        Optional<DailyDigestView> existing = store.findByDate(digestDate);
        if (!force && existing.isPresent() && "DELIVERED".equals(existing.get().deliveryStatus())) {
            return new DailyDigestOutcome(existing.get().itemCount(), 0,
                    new DailyDigestWebhookClient.DeliveryResult(true, "DELIVERED", "今日简报已推送，跳过重复发送"));
        }

        LocalDateTime calculatedAt = TimeUtil.utcNow().withNano(0);
        rankingEngine.recalculateAll();
        int topN = Math.max(1, Math.min(10, properties.getDailyDigest().getTopN()));
        PageResult<RankingService.RankingItem> page = rankings.list(
                RankingType.STAR_GROWTH, "7D", null, null, null, 1, topN);
        if (page.list().isEmpty()) {
            throw new IllegalStateException("暂无完整的官方近 7 天 Star History，无法生成每日增长简报");
        }
        DailyDigestView saved = store.replace(digestDate, page.list(), calculatedAt);
        DailyDigestWebhookClient.DeliveryResult delivery = webhook.deliver(saved);
        store.updateDelivery(store.digestId(digestDate), delivery.status(), delivery.message(),
                delivery.delivered() ? TimeUtil.utcNow().withNano(0) : null);
        return new DailyDigestOutcome(saved.itemCount(), delivery.delivered() ? 0 : deliveryFailed(delivery), delivery);
    }

    private int deliveryFailed(DailyDigestWebhookClient.DeliveryResult delivery) {
        return "FAILED".equals(delivery.status()) ? 1 : 0;
    }

    public record DailyDigestOutcome(int itemCount, int failedCount,
                                     DailyDigestWebhookClient.DeliveryResult delivery) {}
}

