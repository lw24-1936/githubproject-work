INSERT IGNORE INTO gh_system_config(config_key, config_value, value_type, description, is_secret)
VALUES ('github.searchToken', NULL, 'SECRET', 'GitHub Search/Core API Token（AES-GCM 加密，环境变量优先）', 1);

