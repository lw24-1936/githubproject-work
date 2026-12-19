package com.openradar.api.publicapi;

import com.openradar.common.ApiResponse;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class HealthController {
    private final JdbcTemplate jdbc;
    private final RedisConnectionFactory redis;

    public HealthController(JdbcTemplate jdbc, RedisConnectionFactory redis) {
        this.jdbc = jdbc;
        this.redis = redis;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("service", "openradar-backend");
        try {
            result.put("database", jdbc.queryForObject("SELECT 1", Integer.class) == 1 ? "UP" : "DOWN");
        } catch (Exception ex) {
            result.put("database", "DOWN");
            result.put("status", "DEGRADED");
        }
        try {
            result.put("redis", "PONG".equalsIgnoreCase(redis.getConnection().ping()) ? "UP" : "DOWN");
        } catch (Exception ex) {
            result.put("redis", "DOWN");
        }
        return ApiResponse.success(result);
    }
}
