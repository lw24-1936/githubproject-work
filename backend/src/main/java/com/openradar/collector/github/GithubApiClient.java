package com.openradar.collector.github;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.collector.limiter.GithubRateLimiter;
import com.openradar.config.RadarProperties;
import com.openradar.admin.SystemConfigService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class GithubApiClient {
    private final RestClient client;
    private final RadarProperties properties;
    private final GithubRateLimiter limiter;
    private final ObjectMapper objectMapper;
    private final SystemConfigService config;

    public GithubApiClient(RestClient githubRestClient, RadarProperties properties,
                           GithubRateLimiter limiter, ObjectMapper objectMapper,
                           SystemConfigService config) {
        this.client = githubRestClient;
        this.properties = properties;
        this.limiter = limiter;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    public Map<String, Object> searchRepositories(String query, String sort, int page, int perPage) {
        return getJson("/search/repositories?q={q}&sort={sort}&order=desc&page={page}&per_page={perPage}",
                "search", new TypeReference<>() {}, uriVariables(query, sort, page, perPage));
    }

    public Map<String, Object> getRepository(String fullName) {
        String[] parts = repositoryParts(fullName);
        return getJson("/repos/{owner}/{repo}", "core", new TypeReference<>() {},
                Map.of("owner", parts[0], "repo", parts[1]));
    }

    public List<Map<String, Object>> getStarHistory(String fullName, int page, int perPage) {
        String[] parts = repositoryParts(fullName);
        return getJson("/repos/{owner}/{repo}/stargazers/history?per_page={perPage}&page={page}",
                "core", new TypeReference<>() {},
                Map.of("owner", parts[0], "repo", parts[1], "page", page, "perPage", perPage));
    }

    public Map<String, Object> getRateLimit() {
        return getJson("/rate_limit", "core", new TypeReference<>() {}, Map.of());
    }

    private <T> T getJson(String path, String bucket, TypeReference<T> type, Map<String, Object> variables) {
        limiter.acquire(bucket);
        try {
            ResponseEntity<byte[]> response = client.get().uri(path, variables)
                    .headers(this::commonHeaders)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(byte[].class);
            Map<String, String> headers = flattenHeaders(response.getHeaders());
            limiter.updateFromHeaders(bucket, headers);
            byte[] body = response.getBody();
            if (body == null) {
                throw new GithubHttpException(502, "GitHub returned an empty response", 0);
            }
            if (body.length > properties.getGithub().getMaxResponseBytes()) {
                throw new GithubHttpException(413, "GitHub response exceeded configured size limit", 0);
            }
            return objectMapper.readValue(body, type);
        } catch (GithubHttpException ex) {
            throw ex;
        } catch (org.springframework.web.client.RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            Map<String, String> headers = flattenHeaders(ex.getResponseHeaders());
            limiter.updateFromHeaders(bucket, headers);
            long retry = parseLong(headers.get("retry-after"), 0);
            String message = status == 404 ? "GitHub resource was not found or is inaccessible"
                    : "GitHub request failed with HTTP " + status;
            throw new GithubHttpException(status, message, retry);
        } catch (Exception ex) {
            throw new GithubHttpException(502, "GitHub request could not be completed: " + ex.getClass().getSimpleName(), 0);
        }
    }

    private void commonHeaders(HttpHeaders headers) {
        RadarProperties.Github github = properties.getGithub();
        headers.setAccept(List.of(MediaType.parseMediaType("application/vnd.github+json")));
        headers.set("X-GitHub-Api-Version", github.getApiVersion());
        headers.set("User-Agent", "OpenRadar/1.0");
        String token = github.getToken() != null && !github.getToken().isBlank()
                ? github.getToken().trim() : config.getGithubToken();
        if (token != null && !token.isBlank()) {
            headers.setBearerAuth(token.trim());
        }
    }

    private Map<String, String> flattenHeaders(HttpHeaders headers) {
        Map<String, String> result = new LinkedHashMap<>();
        headers.forEach((key, values) -> {
            if (!values.isEmpty()) result.put(key.toLowerCase(), values.get(0));
        });
        return result;
    }

    private Map<String, Object> uriVariables(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        String[] names = {"q", "sort", "page", "perPage", "fullName"};
        for (int i = 0; i < values.length; i++) result.put(names[i], values[i]);
        return result;
    }

    private String[] repositoryParts(String fullName) {
        if (fullName == null || fullName.indexOf('/') <= 0 || fullName.indexOf('/') == fullName.length() - 1
                || fullName.indexOf('/', fullName.indexOf('/') + 1) >= 0) {
            throw new IllegalArgumentException("GitHub repository must be owner/name");
        }
        return fullName.split("/", 2);
    }

    private long parseLong(String value, long fallback) {
        try {
            return value == null ? fallback : Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}

