package com.openradar.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public class RadarProperties {
    private String timezone = "Asia/Shanghai";
    private String publicWebUrl = "http://localhost:5173";
    private String adminToken = "";
    private String encryptionKey = "";
    private final Github github = new Github();
    private final Collector collector = new Collector();
    private final DailyDigest dailyDigest = new DailyDigest();

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getAdminToken() {
        return adminToken;
    }

    public void setAdminToken(String adminToken) {
        this.adminToken = adminToken;
    }

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public String getPublicWebUrl() {
        return publicWebUrl;
    }

    public void setPublicWebUrl(String publicWebUrl) {
        this.publicWebUrl = publicWebUrl;
    }

    public Github getGithub() {
        return github;
    }

    public Collector getCollector() {
        return collector;
    }

    public DailyDigest getDailyDigest() {
        return dailyDigest;
    }

    public static class Github {
        private String baseUrl = "https://api.github.com";
        private String webUrl = "https://github.com";
        private String token = "";
        private String apiVersion = "2026-03-10";
        private String webProxy = "";
        private int connectTimeoutMs = 5000;
        private int readTimeoutMs = 15000;
        private int maxResponseBytes = 5 * 1024 * 1024;

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getWebUrl() { return webUrl; }
        public void setWebUrl(String webUrl) { this.webUrl = webUrl; }
        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }
        public String getApiVersion() { return apiVersion; }
        public void setApiVersion(String apiVersion) { this.apiVersion = apiVersion; }
        public String getWebProxy() { return webProxy; }
        public void setWebProxy(String webProxy) { this.webProxy = webProxy; }
        public int getConnectTimeoutMs() { return connectTimeoutMs; }
        public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
        public int getReadTimeoutMs() { return readTimeoutMs; }
        public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
        public int getMaxResponseBytes() { return maxResponseBytes; }
        public void setMaxResponseBytes(int maxResponseBytes) { this.maxResponseBytes = maxResponseBytes; }
    }

    public static class Collector {
        private boolean schedulingEnabled = false;
        private int searchRequestsPerMinute = 30;
        private int coreRequestsPerHour = 5000;
        private long searchIntervalMs = 2100;
        private long defaultMinStars = 100;
        private long newRepoMinStars = 10;
        private List<String> trendingLanguages = new ArrayList<>(List.of(""));
        private int rankingRetentionDays = 30;
        private int staleAfterMinutes = 360;

        public boolean isSchedulingEnabled() { return schedulingEnabled; }
        public void setSchedulingEnabled(boolean schedulingEnabled) { this.schedulingEnabled = schedulingEnabled; }
        public int getSearchRequestsPerMinute() { return searchRequestsPerMinute; }
        public void setSearchRequestsPerMinute(int searchRequestsPerMinute) { this.searchRequestsPerMinute = searchRequestsPerMinute; }
        public int getCoreRequestsPerHour() { return coreRequestsPerHour; }
        public void setCoreRequestsPerHour(int coreRequestsPerHour) { this.coreRequestsPerHour = coreRequestsPerHour; }
        public long getSearchIntervalMs() { return searchIntervalMs; }
        public void setSearchIntervalMs(long searchIntervalMs) { this.searchIntervalMs = searchIntervalMs; }
        public long getDefaultMinStars() { return defaultMinStars; }
        public void setDefaultMinStars(long defaultMinStars) { this.defaultMinStars = defaultMinStars; }
        public long getNewRepoMinStars() { return newRepoMinStars; }
        public void setNewRepoMinStars(long newRepoMinStars) { this.newRepoMinStars = newRepoMinStars; }
        public List<String> getTrendingLanguages() { return trendingLanguages; }
        public void setTrendingLanguages(List<String> trendingLanguages) { this.trendingLanguages = trendingLanguages; }
        public int getRankingRetentionDays() { return rankingRetentionDays; }
        public void setRankingRetentionDays(int rankingRetentionDays) { this.rankingRetentionDays = rankingRetentionDays; }
        public int getStaleAfterMinutes() { return staleAfterMinutes; }
        public void setStaleAfterMinutes(int staleAfterMinutes) { this.staleAfterMinutes = staleAfterMinutes; }
    }

    public static class DailyDigest {
        private boolean enabled = true;
        private String cron = "0 15 0 * * *";
        private int topN = 10;
        private String webhookUrl = "";
        private String webhookSecret = "";
        private int webhookTimeoutMs = 10000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getCron() { return cron; }
        public void setCron(String cron) { this.cron = cron; }
        public int getTopN() { return topN; }
        public void setTopN(int topN) { this.topN = topN; }
        public String getWebhookUrl() { return webhookUrl; }
        public void setWebhookUrl(String webhookUrl) { this.webhookUrl = webhookUrl; }
        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public int getWebhookTimeoutMs() { return webhookTimeoutMs; }
        public void setWebhookTimeoutMs(int webhookTimeoutMs) { this.webhookTimeoutMs = webhookTimeoutMs; }
    }
}

