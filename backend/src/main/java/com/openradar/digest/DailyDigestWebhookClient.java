package com.openradar.digest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.config.RadarProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class DailyDigestWebhookClient {
    private final RadarProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient client;

    public DailyDigestWebhookClient(RadarProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        Duration timeout = Duration.ofMillis(properties.getDailyDigest().getWebhookTimeoutMs());
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    public DeliveryResult deliver(DailyDigestView digest) {
        String url = properties.getDailyDigest().getWebhookUrl();
        if (url == null || url.isBlank()) {
            return new DeliveryResult(false, "NOT_CONFIGURED", "Webhook 未配置，简报已在站内发布");
        }
        try {
            byte[] body = objectMapper.writeValueAsBytes(payload(digest));
            String secret = properties.getDailyDigest().getWebhookSecret();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("User-Agent", "OpenRadar/1.0 DailyDigest");
            headers.set("X-OpenRadar-Event", "daily_digest");
            if (secret != null && !secret.isBlank()) {
                headers.set("X-OpenRadar-Signature", "sha256=" + sign(body, secret));
            }
            ResponseEntity<Void> response = client.post().uri(url.trim()).headers(h -> h.addAll(headers))
                    .body(body).retrieve().toBodilessEntity();
            if (response.getStatusCode().is2xxSuccessful()) {
                return new DeliveryResult(true, "DELIVERED", "Webhook 已接收每日简报");
            }
            return new DeliveryResult(false, "FAILED", "Webhook 返回 HTTP " + response.getStatusCode().value());
        } catch (org.springframework.web.client.RestClientResponseException ex) {
            return new DeliveryResult(false, "FAILED", "Webhook 返回 HTTP " + ex.getStatusCode().value());
        } catch (Exception ex) {
            Throwable root = ex;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            return new DeliveryResult(false, "FAILED",
                    "Webhook 请求失败：" + root.getClass().getSimpleName());
        }
    }

    private Map<String, Object> payload(DailyDigestView digest) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", "openradar.daily_digest");
        payload.put("version", "1.0");
        payload.put("digestDate", digest.digestDate());
        payload.put("generatedAt", digest.generatedAt());
        payload.put("title", "近 7 天增长最快的 GitHub 开源项目");
        payload.put("periodDays", 7);
        payload.put("itemCount", digest.itemCount());
        payload.put("text", markdownSummary(digest));
        List<Map<String, Object>> items = new ArrayList<>();
        for (DailyDigestView.Item item : digest.items()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", item.rank());
            row.put("fullName", item.fullName());
            row.put("description", item.description());
            row.put("htmlUrl", item.htmlUrl());
            row.put("openRadarUrl", item.openRadarUrl());
            row.put("language", item.language());
            row.put("stars", item.stars());
            row.put("growth7d", item.growth7d());
            row.put("topics", item.topics());
            items.add(row);
        }
        payload.put("items", items);
        return payload;
    }

    private String markdownSummary(DailyDigestView digest) {
        StringBuilder text = new StringBuilder("OpenRadar 每日开源增长简报 · ")
                .append(digest.digestDate()).append('\n')
                .append("口径：GitHub 官方 Star History，近 7 天新增 Star\n\n");
        for (DailyDigestView.Item item : digest.items()) {
            text.append(item.rank()).append(". **").append(item.fullName()).append("**  `+")
                    .append(String.format(java.util.Locale.US, "%,d", item.growth7d())).append("`")
                    .append(item.language() == null ? "" : " · " + item.language())
                    .append("\n   ").append(item.openRadarUrl()).append('\n');
        }
        return text.toString();
    }

    public static String sign(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }

    public record DeliveryResult(boolean delivered, String status, String message) {}
}

