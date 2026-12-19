package com.openradar.repository.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openradar.common.BusinessException;
import com.openradar.common.TimeUtil;
import com.openradar.repository.entity.RepositoryEntity;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CategoryService {
    private static final List<String> TYPE_ORDER = List.of("TOPIC", "LANGUAGE", "KEYWORD");
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private volatile List<Rule> cachedRules = List.of();
    private volatile long cachedRulesLoadedAt = 0;

    public CategoryService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void classify(RepositoryEntity repo, List<String> topics) {
        List<Map<String, Object>> current = jdbc.queryForList(
                "SELECT is_manual FROM gh_repo_category WHERE repository_id=?", repo.getId());
        if (!current.isEmpty() && Boolean.TRUE.equals(toBoolean(current.get(0).get("is_manual")))) {
            return;
        }
        List<Rule> rules = loadRules();
        Match match = match(repo, topics, rules);
        long categoryId;
        String matchedBy;
        BigDecimal confidence;
        if (match != null) {
            categoryId = match.categoryId;
            matchedBy = match.type;
            confidence = match.weight;
        } else {
            categoryId = categoryId("other");
            matchedBy = "DEFAULT";
            confidence = BigDecimal.ZERO;
        }
        jdbc.update("""
                INSERT INTO gh_repo_category(repository_id, category_id, matched_by, rule_version, confidence, is_manual)
                VALUES (?, ?, ?, 1, ?, 0)
                ON DUPLICATE KEY UPDATE category_id=VALUES(category_id), matched_by=VALUES(matched_by),
                    rule_version=VALUES(rule_version), confidence=VALUES(confidence)
                """, repo.getId(), categoryId, matchedBy, confidence);
    }

    public long categoryId(String key) {
        List<Long> ids = jdbc.query("SELECT id FROM gh_category WHERE category_key=? AND enabled=1",
                (rs, row) -> rs.getLong(1), key);
        if (ids.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "分类不存在或已停用");
        }
        return ids.get(0);
    }

    @Transactional
    public void setManual(long repositoryId, String categoryKey) {
        long categoryId = categoryId(categoryKey);
        jdbc.update("""
                INSERT INTO gh_repo_category(repository_id, category_id, matched_by, rule_version, confidence, is_manual)
                VALUES (?, ?, 'MANUAL', 1, 1.0, 1)
                ON DUPLICATE KEY UPDATE category_id=VALUES(category_id), matched_by='MANUAL',
                    confidence=1.0, is_manual=1
                """, repositoryId, categoryId);
    }

    public int recalculateAll() {
        List<Long> ids = jdbc.query("SELECT id FROM gh_repository", (rs, row) -> rs.getLong(1));
        int changed = 0;
        for (Long id : ids) {
            RepositoryEntity placeholder = new RepositoryEntity();
            placeholder.setId(id);
            placeholder.setFullName(jdbc.queryForObject("SELECT full_name FROM gh_repository WHERE id=?",
                    String.class, id));
            placeholder.setDescription(jdbc.queryForObject("SELECT description FROM gh_repository WHERE id=?",
                    String.class, id));
            placeholder.setPrimaryLanguage(jdbc.queryForObject("SELECT primary_language FROM gh_repository WHERE id=?",
                    String.class, id));
            List<String> topics = jdbc.query("SELECT topic FROM gh_repo_topic WHERE repository_id=?",
                    (rs, row) -> rs.getString(1), id);
            classify(placeholder, topics);
            changed++;
        }
        return changed;
    }

    public List<Map<String, Object>> listCategories() {
        return jdbc.queryForList("""
                SELECT id, category_key AS categoryKey, category_name AS categoryName, description,
                       sort_no AS sortNo, enabled
                FROM gh_category ORDER BY sort_no, id
                """);
    }

    public List<Map<String, Object>> listRules() {
        return jdbc.queryForList("""
                SELECT r.id, r.category_id AS categoryId, c.category_key AS categoryKey,
                       c.category_name AS categoryName, r.rule_type AS ruleType, r.rule_value AS ruleValue,
                       r.priority, r.weight, r.enabled
                FROM gh_category_rule r JOIN gh_category c ON c.id=r.category_id
                ORDER BY r.priority, c.sort_no, r.rule_type, r.rule_value
                """);
    }

    private List<Rule> loadRules() {
        long now = System.currentTimeMillis();
        if (!cachedRules.isEmpty() && now - cachedRulesLoadedAt < 60_000) {
            return cachedRules;
        }
        List<Rule> loaded = jdbc.query("""
                SELECT r.category_id, r.rule_type, r.rule_value, r.priority, r.weight
                FROM gh_category_rule r JOIN gh_category c ON c.id=r.category_id
                WHERE r.enabled=1 AND c.enabled=1
                ORDER BY CASE r.rule_type WHEN 'TOPIC' THEN 1 WHEN 'LANGUAGE' THEN 2 ELSE 3 END,
                         r.priority ASC, r.weight DESC
                """, (rs, row) -> new Rule(rs.getLong("category_id"), rs.getString("rule_type"),
                rs.getString("rule_value").toLowerCase(Locale.ROOT), rs.getInt("priority"),
                rs.getBigDecimal("weight")));
        cachedRules = List.copyOf(loaded);
        cachedRulesLoadedAt = now;
        return cachedRules;
    }

    private Match match(RepositoryEntity repo, List<String> topics, List<Rule> rules) {
        List<String> normalizedTopics = topics.stream().map(t -> t.toLowerCase(Locale.ROOT)).toList();
        String language = repo.getPrimaryLanguage() == null ? "" : repo.getPrimaryLanguage().toLowerCase(Locale.ROOT);
        String text = ((repo.getFullName() == null ? "" : repo.getFullName()) + " "
                + (repo.getDescription() == null ? "" : repo.getDescription())).toLowerCase(Locale.ROOT);
        for (String type : TYPE_ORDER) {
            for (Rule rule : rules) {
                if (!rule.type.equals(type)) continue;
                boolean matched = switch (type) {
                    case "TOPIC" -> normalizedTopics.contains(rule.value);
                    case "LANGUAGE" -> language.equals(rule.value);
                    default -> text.contains(rule.value);
                };
                if (matched) {
                    return new Match(rule.categoryId, type, rule.weight);
                }
            }
        }
        return null;
    }

    public Map<String, Object> createCategory(Map<String, Object> request) {
        String key = required(request, "categoryKey");
        String name = required(request, "categoryName");
        jdbc.update("INSERT INTO gh_category(category_key, category_name, description, sort_no, enabled) VALUES (?,?,?,?,?)",
                key, name, string(request.get("description")), integer(request.get("sortNo"), 50),
                bool(request.get("enabled"), true));
        Long id = jdbc.queryForObject("SELECT id FROM gh_category WHERE category_key=?", Long.class, key);
        return Map.of("id", id);
    }

    public void updateCategory(long id, Map<String, Object> request) {
        jdbc.update("""
                UPDATE gh_category SET category_name=COALESCE(?,category_name),
                    description=COALESCE(?,description), sort_no=COALESCE(?,sort_no),
                    enabled=COALESCE(?,enabled) WHERE id=?
                """, nullableString(request.get("categoryName")), nullableString(request.get("description")),
                request.get("sortNo"), request.containsKey("enabled") ? bool(request.get("enabled"), true) : null, id);
    }

    public Map<String, Object> createRule(Map<String, Object> request) {
        String key = required(request, "categoryKey");
        String type = required(request, "ruleType").toUpperCase(Locale.ROOT);
        if (!TYPE_ORDER.contains(type)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "ruleType 只允许 TOPIC/LANGUAGE/KEYWORD");
        }
        String value = required(request, "ruleValue");
        long categoryId = categoryId(key);
        jdbc.update("""
                INSERT INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight, enabled)
                VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE priority=VALUES(priority), weight=VALUES(weight), enabled=VALUES(enabled)
                """, categoryId, type, value, integer(request.get("priority"), 100),
                decimal(request.get("weight"), BigDecimal.ONE), bool(request.get("enabled"), true));
        Long id = jdbc.queryForObject("""
                SELECT id FROM gh_category_rule WHERE category_id=? AND rule_type=? AND rule_value=?
                """, Long.class, categoryId, type, value);
        return Map.of("id", id);
    }

    public void updateRule(long id, Map<String, Object> request) {
        jdbc.update("""
                UPDATE gh_category_rule SET rule_value=COALESCE(?,rule_value),
                    priority=COALESCE(?,priority), weight=COALESCE(?,weight),
                    enabled=COALESCE(?,enabled) WHERE id=?
                """, nullableString(request.get("ruleValue")), request.get("priority"), request.get("weight"),
                request.containsKey("enabled") ? bool(request.get("enabled"), true) : null, id);
    }

    public void deleteRule(long id) {
        jdbc.update("DELETE FROM gh_category_rule WHERE id=?", id);
    }

    private Boolean toBoolean(Object value) {
        return value instanceof Boolean b ? b : value instanceof Number n && n.intValue() == 1;
    }

    private String required(Map<String, Object> request, String key) {
        String value = nullableString(request.get(key));
        if (value == null || value.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, key + " 不能为空");
        }
        return value.trim();
    }

    private String nullableString(Object value) {
        return value == null ? null : value.toString();
    }

    private String string(Object value) {
        return value == null ? "" : value.toString();
    }

    private int integer(Object value, int fallback) {
        return value instanceof Number n ? n.intValue() : fallback;
    }

    private boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean b ? b : fallback;
    }

    private BigDecimal decimal(Object value, BigDecimal fallback) {
        if (value == null) return fallback;
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private record Rule(long categoryId, String type, String value, int priority, BigDecimal weight) {}
    private record Match(long categoryId, String type, BigDecimal weight) {}
}
