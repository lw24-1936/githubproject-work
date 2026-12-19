package com.openradar.admin;

import com.openradar.common.BusinessException;
import com.openradar.config.RadarProperties;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SystemConfigService {
    private static final String SECRET_PREFIX = "enc:v1:";
    private final JdbcTemplate jdbc;
    private final RadarProperties properties;
    private final SecureRandom random = new SecureRandom();

    public SystemConfigService(JdbcTemplate jdbc, RadarProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public List<Map<String, Object>> listMasked() {
        return jdbc.query("""
                SELECT config_key, config_value, value_type, description, is_secret
                FROM gh_system_config ORDER BY config_key
                """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            boolean secret = rs.getBoolean("is_secret");
            String value = rs.getString("config_value");
            String key = rs.getString("config_key");
            boolean masked = configured(value) || ("github.searchToken".equals(key)
                    && properties.getGithub().getToken() != null
                    && !properties.getGithub().getToken().isBlank());
            item.put("key", key);
            item.put("value", secret ? (masked ? "••••••••" : "") : value);
            item.put("valueType", rs.getString("value_type"));
            item.put("description", rs.getString("description"));
            item.put("secret", secret);
            return item;
        });
    }

    public String getGithubToken() {
        if (properties.getGithub().getToken() != null && !properties.getGithub().getToken().isBlank()) {
            return properties.getGithub().getToken();
        }
        String encrypted = getRaw("github.searchToken");
        return encrypted == null || encrypted.isBlank() ? "" : decrypt(encrypted);
    }

    public boolean githubTokenConfigured() {
        return (properties.getGithub().getToken() != null && !properties.getGithub().getToken().isBlank())
                || configured(getRaw("github.searchToken"));
    }

    @Transactional
    public int update(Map<String, Object> values) {
        int changed = 0;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Map<String, Object> existing = find(entry.getKey());
            if (existing == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "未知配置项：" + entry.getKey());
            }
            boolean secret = Boolean.TRUE.equals(existing.get("secret"));
            String value = entry.getValue() == null ? null : entry.getValue().toString().trim();
            if (secret) {
                if (value == null || value.isBlank() || value.equals("••••••••")) continue;
                if (properties.getEncryptionKey() == null || properties.getEncryptionKey().length() < 16) {
                    throw new BusinessException(HttpStatus.BAD_REQUEST,
                            "保存密钥前需要在部署环境配置至少 16 位的 RADAR_ENCRYPTION_KEY");
                }
                value = encrypt(value);
            }
            String type = String.valueOf(existing.get("valueType"));
            validateValue(type, value);
            jdbc.update("UPDATE gh_system_config SET config_value=? WHERE config_key=?", value, entry.getKey());
            changed++;
        }
        return changed;
    }

    private void validateValue(String type, String value) {
        if (value == null) return;
        try {
            switch (type) {
                case "INTEGER" -> Long.parseLong(value);
                case "BOOLEAN" -> {
                    if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
                        throw new IllegalArgumentException();
                    }
                }
                case "JSON" -> new com.fasterxml.jackson.databind.ObjectMapper().readTree(value);
                default -> {}
            }
        } catch (Exception ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "配置值与声明类型不一致：" + type);
        }
    }

    private Map<String, Object> find(String key) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT config_key, value_type, is_secret FROM gh_system_config WHERE config_key=?
                """, key);
        if (rows.isEmpty()) return null;
        Map<String, Object> row = rows.get(0);
        return Map.of("key", row.get("config_key"), "valueType", row.get("value_type"),
                "secret", row.get("is_secret") instanceof Number n ? n.intValue() == 1
                        : Boolean.TRUE.equals(row.get("is_secret")));
    }

    private String getRaw(String key) {
        List<String> values = jdbc.query("SELECT config_value FROM gh_system_config WHERE config_key=?",
                (rs, row) -> rs.getString(1), key);
        return values.isEmpty() ? null : values.get(0);
    }

    private boolean configured(String value) {
        return value != null && !value.isBlank();
    }

    private String encrypt(String plaintext) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted);
            return SECRET_PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to encrypt secret configuration", ex);
        }
    }

    private String decrypt(String value) {
        if (!value.startsWith(SECRET_PREFIX)) return "";
        try {
            byte[] bytes = Base64.getDecoder().decode(value.substring(SECRET_PREFIX.length()));
            byte[] nonce = java.util.Arrays.copyOfRange(bytes, 0, 12);
            byte[] ciphertext = java.util.Arrays.copyOfRange(bytes, 12, bytes.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            return "";
        }
    }

    private SecretKeySpec key() throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(properties.getEncryptionKey().getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }
}
