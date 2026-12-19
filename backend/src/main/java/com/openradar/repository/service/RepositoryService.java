package com.openradar.repository.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.common.TimeUtil;
import com.openradar.repository.entity.RepositoryEntity;
import com.openradar.repository.mapper.RepositoryMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RepositoryService {
    private final RepositoryMapper repositoryMapper;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final CategoryService categoryService;

    public RepositoryService(RepositoryMapper repositoryMapper, JdbcTemplate jdbc,
                             ObjectMapper objectMapper, CategoryService categoryService) {
        this.repositoryMapper = repositoryMapper;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.categoryService = categoryService;
    }

    @Transactional
    public RepositoryEntity upsertFromGithub(Map<String, Object> json, String source) {
        long githubId = number(json.get("id"));
        String fullName = text(json.get("full_name"));
        if (githubId <= 0 || fullName == null || !fullName.contains("/")) {
            throw new IllegalArgumentException("GitHub repository payload is missing id or full_name");
        }
        RepositoryEntity entity = repositoryMapper.selectOne(new LambdaQueryWrapper<RepositoryEntity>()
                .eq(RepositoryEntity::getGithubRepoId, githubId).last("LIMIT 1"));
        boolean created = entity == null;
        if (created) {
            entity = new RepositoryEntity();
            entity.setGithubRepoId(githubId);
            entity.setCreatedAt(TimeUtil.utcNow());
            entity.setDataStatus("ACTIVE");
        }
        Map<String, Object> owner = map(json.get("owner"));
        entity.setFullName(fullName);
        entity.setOwnerName(text(owner.get("login")));
        entity.setRepoName(fullName.substring(fullName.indexOf('/') + 1));
        entity.setHtmlUrl(text(json.get("html_url")));
        entity.setDescription(truncate(text(json.get("description")), 4000));
        entity.setHomepage(truncate(text(json.get("homepage")), 500));
        entity.setPrimaryLanguage(truncate(text(json.get("language")), 100));
        entity.setStarsCount(number(json.get("stargazers_count")));
        entity.setForksCount(number(json.get("forks_count")));
        entity.setWatchersCount(number(json.get("watchers_count")));
        entity.setOpenIssuesCount(number(json.get("open_issues_count")));
        entity.setIsFork(bool(json.get("fork")));
        entity.setIsArchived(bool(json.get("archived")));
        entity.setIsDisabled(bool(json.get("disabled")));
        Map<String, Object> license = map(json.get("license"));
        entity.setLicenseSpdx(truncate(text(license.get("spdx_id")), 100));
        entity.setGithubCreatedAt(dateTime(json.get("created_at")));
        entity.setGithubUpdatedAt(dateTime(json.get("updated_at")));
        entity.setGithubPushedAt(dateTime(json.get("pushed_at")));
        entity.setLastMetadataSyncedAt(TimeUtil.utcNow());
        entity.setUpdatedAt(TimeUtil.utcNow());
        if (created) {
            repositoryMapper.insert(entity);
        } else {
            repositoryMapper.updateById(entity);
        }
        replaceTopics(entity.getId(), stringList(json.get("topics")));
        saveSnapshot(entity, source);
        categoryService.classify(entity, stringList(json.get("topics")));
        return entity;
    }

    public RepositoryEntity findById(long id) {
        return repositoryMapper.selectById(id);
    }

    public RepositoryEntity findByGithubId(long githubId) {
        return repositoryMapper.selectOne(new LambdaQueryWrapper<RepositoryEntity>()
                .eq(RepositoryEntity::getGithubRepoId, githubId).last("LIMIT 1"));
    }

    public RepositoryEntity findByFullName(String fullName) {
        return repositoryMapper.selectOne(new LambdaQueryWrapper<RepositoryEntity>()
                .eq(RepositoryEntity::getFullName, fullName).last("LIMIT 1"));
    }

    private void replaceTopics(Long repositoryId, List<String> topics) {
        jdbc.update("DELETE FROM gh_repo_topic WHERE repository_id = ?", repositoryId);
        Set<String> unique = new LinkedHashSet<>();
        for (String topic : topics) {
            String normalized = topic == null ? "" : topic.trim().toLowerCase();
            if (!normalized.isBlank() && normalized.length() <= 100) {
                unique.add(normalized);
            }
        }
        if (!unique.isEmpty()) {
            List<Object[]> args = unique.stream().map(t -> new Object[]{repositoryId, t}).toList();
            jdbc.batchUpdate("INSERT IGNORE INTO gh_repo_topic(repository_id, topic) VALUES (?, ?)", args);
        }
    }

    private void saveSnapshot(RepositoryEntity repo, String source) {
        LocalDateTime snapshotAt = TimeUtil.utcNow().withNano(0);
        jdbc.update("""
                INSERT INTO gh_repo_snapshot(repository_id, stars_count, forks_count, watchers_count,
                    open_issues_count, pushed_at, snapshot_at, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE stars_count=VALUES(stars_count), forks_count=VALUES(forks_count),
                    watchers_count=VALUES(watchers_count), open_issues_count=VALUES(open_issues_count),
                    pushed_at=VALUES(pushed_at)
                """, repo.getId(), repo.getStarsCount(), repo.getForksCount(), repo.getWatchersCount(),
                repo.getOpenIssuesCount(), repo.getGithubPushedAt(), snapshotAt, source);
    }

    public void registerCandidate(long repositoryId, String source, String priority) {
        List<String> existing = jdbc.query("SELECT candidate_sources FROM gh_candidate_pool WHERE repository_id=?",
                (rs, row) -> rs.getString(1), repositoryId);
        Set<String> sources = new LinkedHashSet<>();
        if (!existing.isEmpty() && existing.get(0) != null) {
            try {
                sources.addAll(objectMapper.readValue(existing.get(0), new TypeReference<List<String>>() {}));
            } catch (Exception ignored) {
                // A malformed prior value is replaced by the current trustworthy source label.
            }
        }
        sources.add(source);
        try {
            String sourcesJson = objectMapper.writeValueAsString(new ArrayList<>(sources));
            LocalDateTime now = TimeUtil.utcNow();
            jdbc.update("""
                    INSERT INTO gh_candidate_pool(repository_id, candidate_sources, priority_level, enabled,
                        next_history_sync_at)
                    VALUES (?, ?, ?, 1, ?)
                    ON DUPLICATE KEY UPDATE candidate_sources=VALUES(candidate_sources),
                        priority_level=LEAST(priority_level, VALUES(priority_level))
                    """, repositoryId, sourcesJson, priority, now);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize candidate source", ex);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> raw ? (Map<String, Object>) raw : Map.of();
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> raw)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (Object item : raw) {
            if (item != null) {
                result.add(item.toString());
            }
        }
        return result;
    }

    private long number(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private boolean bool(Object value) {
        return value instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(value));
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private LocalDateTime dateTime(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.toString()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (Exception ignored) {
            return null;
        }
    }
}

