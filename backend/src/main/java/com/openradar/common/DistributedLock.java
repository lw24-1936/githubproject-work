package com.openradar.common;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class DistributedLock {
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);
    private final StringRedisTemplate redis;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public DistributedLock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Lease tryAcquire(String name, Duration ttl) {
        ReentrantLock local = localLocks.computeIfAbsent(name, ignored -> new ReentrantLock());
        if (!local.tryLock()) {
            return null;
        }
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redis.opsForValue().setIfAbsent("collector:lock:" + name, token, ttl);
            if (Boolean.TRUE.equals(acquired)) {
                return new Lease(name, token, local);
            }
        } catch (Exception ignored) {
            return new Lease(name, token, local);
        }
        local.unlock();
        return null;
    }

    public final class Lease implements AutoCloseable {
        private final String name;
        private final String token;
        private final ReentrantLock local;
        private boolean closed;

        private Lease(String name, String token, ReentrantLock local) {
            this.name = name;
            this.token = token;
            this.local = local;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            try {
                redis.execute(RELEASE_SCRIPT, List.of("collector:lock:" + name), token);
            } catch (Exception ignored) {
                // The TTL guarantees eventual release when Redis is temporarily unavailable.
            } finally {
                local.unlock();
            }
        }
    }
}

