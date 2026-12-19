package com.openradar.collector.limiter;

import com.openradar.config.RadarProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serializes collectors per resource bucket. Redis coordinates instances; the local
 * deque is a safe fallback when Redis is unavailable.
 */
@Component
public class GithubRateLimiter {
    private static final Logger log = LoggerFactory.getLogger(GithubRateLimiter.class);
    private static final DefaultRedisScript<Long> ACQUIRE_SCRIPT = new DefaultRedisScript<>("""
            local paused = redis.call('pttl', KEYS[2])
            if paused > 0 then return paused end
            local count = tonumber(redis.call('get', KEYS[1]) or '0')
            if count >= tonumber(ARGV[1]) then
              local ttl = redis.call('pttl', KEYS[1])
              if ttl < 1 then ttl = tonumber(ARGV[2]) end
              return ttl
            end
            count = redis.call('incr', KEYS[1])
            if count == 1 then redis.call('pexpire', KEYS[1], ARGV[2]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final RadarProperties properties;
    private final Map<String, Deque<Long>> localWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> localPausedUntil = new ConcurrentHashMap<>();
    private final Map<String, Object> localMonitors = new ConcurrentHashMap<>();

    public GithubRateLimiter(StringRedisTemplate redis, RadarProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public void acquire(String bucket) {
        long windowMillis = "search".equals(bucket) ? 60_000 : 3_600_000;
        int limit = "search".equals(bucket)
                ? properties.getCollector().getSearchRequestsPerMinute()
                : properties.getCollector().getCoreRequestsPerHour();
        synchronized (localMonitors.computeIfAbsent(bucket, ignored -> new Object())) {
            waitWhilePaused(bucket, windowMillis);
            if ("search".equals(bucket)) {
                enforceSearchInterval();
            }
            long wait = redisWait(bucket, limit, windowMillis);
            if (wait < 0) {
                wait = localWait(bucket, limit, windowMillis);
            }
            if (wait > 0) {
                sleep(wait + 50);
            }
            recordLocal(bucket);
        }
    }

    public void updateFromHeaders(String bucket, Map<String, String> headers) {
        String remaining = header(headers, "x-ratelimit-remaining");
        String reset = header(headers, "x-ratelimit-reset");
        String retryAfter = header(headers, "retry-after");
        long pauseMillis = parseLong(retryAfter, 0) * 1000;
        if (remaining != null && parseLong(remaining, 1) <= 0 && reset != null) {
            long resetMillis = parseLong(reset, 0) * 1000;
            pauseMillis = Math.max(pauseMillis, resetMillis - System.currentTimeMillis());
        }
        if (pauseMillis > 0) {
            pause(bucket, pauseMillis);
        }
        try {
            Long resetEpoch = reset == null ? null : parseLong(reset, 0);
            LocalDateTime resetAt = resetEpoch == null || resetEpoch <= 0 ? null
                    : LocalDateTime.ofEpochSecond(resetEpoch, 0, ZoneOffset.UTC);
            redis.opsForHash().putAll("github:ratelimit:" + bucket, Map.of(
                    "remaining", remaining == null ? "" : remaining,
                    "limit", header(headers, "x-ratelimit-limit") == null ? "" : header(headers, "x-ratelimit-limit"),
                    "resetAt", resetAt == null ? "" : resetAt.toString()));
        } catch (Exception ignored) {
            // Observability metadata is best effort.
        }
    }

    public void pause(String bucket, long pauseMillis) {
        long until = System.currentTimeMillis() + Math.max(0, pauseMillis);
        localPausedUntil.merge(bucket, until, Math::max);
        try {
            redis.opsForValue().set("github:pause:" + bucket, "1", Duration.ofMillis(Math.max(1, pauseMillis)));
        } catch (Exception ignored) {
            // Local pause still protects this process.
        }
    }

    private long redisWait(String bucket, int limit, long windowMillis) {
        try {
            Long wait = redis.execute(ACQUIRE_SCRIPT,
                    List.of("github:ratelimit:" + bucket, "github:pause:" + bucket),
                    String.valueOf(limit), String.valueOf(windowMillis));
            return wait == null ? -1 : wait;
        } catch (Exception ex) {
            log.debug("Redis rate limiter unavailable, using local window: {}", ex.getClass().getSimpleName());
            return -1;
        }
    }

    private long localWait(String bucket, int limit, long windowMillis) {
        long now = System.currentTimeMillis();
        Deque<Long> queue = localWindows.computeIfAbsent(bucket, ignored -> new ArrayDeque<>());
        while (!queue.isEmpty() && now - queue.peekFirst() >= windowMillis) {
            queue.removeFirst();
        }
        if (queue.size() < limit) {
            return 0;
        }
        return Math.max(1, windowMillis - (now - queue.peekFirst()));
    }

    private void recordLocal(String bucket) {
        localWindows.computeIfAbsent(bucket, ignored -> new ArrayDeque<>()).addLast(System.currentTimeMillis());
    }

    private void waitWhilePaused(String bucket, long windowMillis) {
        long now = System.currentTimeMillis();
        long localUntil = localPausedUntil.getOrDefault(bucket, 0L);
        long pause = Math.max(0, localUntil - now);
        try {
            Long ttl = redis.getExpire("github:pause:" + bucket, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (ttl != null && ttl > pause) {
                pause = ttl;
            }
        } catch (Exception ignored) {
            // Local state is enough.
        }
        if (pause > 0) {
            sleep(Math.min(pause + 20, windowMillis));
        }
    }

    private void enforceSearchInterval() {
        long interval = properties.getCollector().getSearchIntervalMs();
        if (interval <= 0) return;
        String key = "github:gate:search";
        try {
            while (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(
                    key, "1", Duration.ofMillis(interval)))) {
                Long ttl = redis.getExpire(key, java.util.concurrent.TimeUnit.MILLISECONDS);
                sleep(Math.max(100, ttl == null ? interval : ttl));
            }
            return;
        } catch (Exception ignored) {
            // Use local search interval when Redis is unavailable.
        }
        long last = localPausedUntil.getOrDefault("__search_gate", 0L);
        long wait = interval - (System.currentTimeMillis() - last);
        if (wait > 0) sleep(wait);
        localPausedUntil.put("__search_gate", System.currentTimeMillis());
    }

    private String header(Map<String, String> headers, String name) {
        return headers.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private long parseLong(String value, long fallback) {
        try {
            return value == null ? fallback : Long.parseLong(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Collector interrupted while waiting for rate limit", ex);
        }
    }
}

