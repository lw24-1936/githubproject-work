package com.openradar.collector.trending;

import com.openradar.collector.github.GithubHttpException;
import com.openradar.collector.limiter.GithubRateLimiter;
import com.openradar.config.RadarProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.time.Duration;

@Component
public class GithubWebClient {
    private final RestClient client;
    private final RadarProperties properties;
    private final GithubRateLimiter limiter;

    public GithubWebClient(RadarProperties properties, GithubRateLimiter limiter) {
        this.properties = properties;
        this.limiter = limiter;
        RadarProperties.Github github = properties.getGithub();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(github.getConnectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        if (github.getWebProxy() != null && !github.getWebProxy().isBlank()) {
            URI proxyUri = URI.create(github.getWebProxy().trim());
            if (proxyUri.getHost() == null || proxyUri.getPort() <= 0) {
                throw new IllegalArgumentException("GITHUB_WEB_PROXY must be an http://host:port URL");
            }
            httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(github.getConnectTimeoutMs()))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .proxy(ProxySelector.of(new InetSocketAddress(proxyUri.getHost(), proxyUri.getPort())))
                    .build();
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(Math.max(20_000, github.getReadTimeoutMs())));
        this.client = RestClient.builder().baseUrl(properties.getGithub().getWebUrl())
                .requestFactory(requestFactory).build();
    }

    public String fetchTrending(String language) {
        limiter.acquire("web");
        String path = language == null || language.isBlank() ? "/trending?since=weekly"
                : "/trending/" + language + "?since=weekly";
        try {
            String html = client.get().uri(path)
                    .header(HttpHeaders.USER_AGENT, "OpenRadar/1.0 (+https://github.com)")
                    .header(HttpHeaders.ACCEPT, "text/html,application/xhtml+xml")
                    .retrieve().body(String.class);
            if (html == null || html.length() > properties.getGithub().getMaxResponseBytes()) {
                throw new GithubHttpException(502, "Trending page was empty or exceeded response limit", 0);
            }
            return html;
        } catch (GithubHttpException ex) {
            throw ex;
        } catch (org.springframework.web.client.RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            long retry = 0;
            String value = ex.getResponseHeaders() == null ? null
                    : ex.getResponseHeaders().getFirst("Retry-After");
            try {
                if (value != null) retry = Long.parseLong(value);
            } catch (NumberFormatException ignored) {}
            if (status == 403 || status == 429) limiter.pause("web", Math.max(60, retry) * 1000);
            throw new GithubHttpException(status, "Trending request failed with HTTP " + status, retry);
        } catch (Exception ex) {
            Throwable root = ex;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String detail = root.getMessage() == null ? "" : ": " + root.getMessage();
            throw new GithubHttpException(502, "Trending request failed: "
                    + root.getClass().getSimpleName() + detail, 0);
        }
    }
}

