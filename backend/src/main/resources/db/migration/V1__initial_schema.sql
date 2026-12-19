CREATE TABLE IF NOT EXISTS gh_repository (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  github_repo_id BIGINT NOT NULL,
  full_name VARCHAR(255) NOT NULL,
  owner_name VARCHAR(120) NOT NULL,
  repo_name VARCHAR(150) NOT NULL,
  html_url VARCHAR(500) NOT NULL,
  description TEXT,
  homepage VARCHAR(500),
  primary_language VARCHAR(100),
  stars_count BIGINT NOT NULL DEFAULT 0,
  forks_count BIGINT NOT NULL DEFAULT 0,
  watchers_count BIGINT NOT NULL DEFAULT 0,
  open_issues_count BIGINT NOT NULL DEFAULT 0,
  is_fork TINYINT NOT NULL DEFAULT 0,
  is_archived TINYINT NOT NULL DEFAULT 0,
  is_disabled TINYINT NOT NULL DEFAULT 0,
  license_spdx VARCHAR(100),
  github_created_at DATETIME,
  github_updated_at DATETIME,
  github_pushed_at DATETIME,
  last_metadata_synced_at DATETIME,
  data_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_github_repo_id (github_repo_id),
  UNIQUE KEY uk_full_name (full_name),
  KEY idx_repo_stars (stars_count),
  KEY idx_repo_created (github_created_at),
  KEY idx_repo_pushed (github_pushed_at),
  KEY idx_repo_language (primary_language),
  KEY idx_repo_status (data_status, is_fork, is_archived)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_repo_topic (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  topic VARCHAR(100) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_repo_topic (repository_id, topic),
  KEY idx_topic (topic),
  CONSTRAINT fk_topic_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_repo_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  stars_count BIGINT NOT NULL,
  forks_count BIGINT NOT NULL DEFAULT 0,
  watchers_count BIGINT NOT NULL DEFAULT 0,
  open_issues_count BIGINT NOT NULL DEFAULT 0,
  pushed_at DATETIME,
  snapshot_at DATETIME NOT NULL,
  source VARCHAR(30) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_repo_snapshot (repository_id, snapshot_at, source),
  KEY idx_snapshot_at (snapshot_at),
  KEY idx_repo_time (repository_id, snapshot_at),
  CONSTRAINT fk_snapshot_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_category (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  category_key VARCHAR(50) NOT NULL,
  category_name VARCHAR(80) NOT NULL,
  description VARCHAR(300),
  sort_no INT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_category_key (category_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_category_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  category_id BIGINT NOT NULL,
  rule_type VARCHAR(24) NOT NULL,
  rule_value VARCHAR(150) NOT NULL,
  priority INT NOT NULL DEFAULT 100,
  weight DECIMAL(6,3) NOT NULL DEFAULT 1.000,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rule (category_id, rule_type, rule_value),
  KEY idx_rule_match (rule_type, rule_value, enabled, priority),
  CONSTRAINT fk_rule_category FOREIGN KEY (category_id) REFERENCES gh_category(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_repo_category (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  matched_by VARCHAR(24) NOT NULL,
  rule_version INT NOT NULL DEFAULT 1,
  confidence DECIMAL(5,4),
  is_manual TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_repo_category (repository_id),
  KEY idx_repo_category_category (category_id),
  CONSTRAINT fk_repo_category_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE,
  CONSTRAINT fk_repo_category_category FOREIGN KEY (category_id) REFERENCES gh_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_trending_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  period_type VARCHAR(16) NOT NULL DEFAULT 'WEEKLY',
  language_filter VARCHAR(100) NOT NULL DEFAULT '',
  period_stars BIGINT,
  total_stars BIGINT,
  period_text VARCHAR(100),
  rank_position INT,
  source_url VARCHAR(500) NOT NULL,
  fetched_at DATETIME NOT NULL,
  parse_status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
  parse_message VARCHAR(500),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_trending_capture (repository_id, period_type, language_filter, fetched_at),
  KEY idx_trending_period (period_type, fetched_at, period_stars),
  CONSTRAINT fk_trending_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_star_history_week (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  week_timestamp BIGINT NOT NULL,
  week_start_date DATE,
  total_stars INT NOT NULL DEFAULT 0,
  days_json JSON NOT NULL,
  source_api_version VARCHAR(30) NOT NULL,
  fetched_at DATETIME NOT NULL,
  validation_status VARCHAR(20) NOT NULL DEFAULT 'COMPLETE',
  validation_message VARCHAR(300),
  response_sha256 VARCHAR(64),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_repo_week (repository_id, week_timestamp),
  KEY idx_week_start (week_start_date),
  CONSTRAINT fk_history_week_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_star_history_day (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  star_date DATE NOT NULL,
  star_count INT NOT NULL DEFAULT 0,
  source_week_timestamp BIGINT NOT NULL,
  coverage_status VARCHAR(20) NOT NULL DEFAULT 'COMPLETE',
  fetched_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_repo_day (repository_id, star_date),
  KEY idx_date_count (star_date, star_count),
  KEY idx_repo_date (repository_id, star_date),
  CONSTRAINT fk_history_day_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_candidate_pool (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  repository_id BIGINT NOT NULL,
  candidate_sources JSON NOT NULL,
  priority_level VARCHAR(8) NOT NULL DEFAULT 'P2',
  enabled TINYINT NOT NULL DEFAULT 1,
  last_history_synced_at DATETIME,
  next_history_sync_at DATETIME,
  last_sync_status VARCHAR(20),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_candidate_repo (repository_id),
  KEY idx_candidate_schedule (enabled, priority_level, next_history_sync_at),
  CONSTRAINT fk_candidate_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_ranking_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ranking_type VARCHAR(30) NOT NULL,
  period_key VARCHAR(30) NOT NULL DEFAULT 'ALL',
  category_id BIGINT NOT NULL DEFAULT 0,
  repository_id BIGINT NOT NULL,
  rank_position INT NOT NULL,
  metric_value BIGINT NOT NULL,
  metric_label VARCHAR(80) NOT NULL,
  data_coverage VARCHAR(20) NOT NULL DEFAULT 'COMPLETE',
  calculated_at DATETIME NOT NULL,
  calculation_version INT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_ranking_item (ranking_type, period_key, category_id, repository_id, calculated_at),
  KEY idx_ranking_query (ranking_type, period_key, calculated_at, rank_position),
  CONSTRAINT fk_ranking_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_collect_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_no VARCHAR(64) NOT NULL,
  task_type VARCHAR(30) NOT NULL,
  task_params JSON,
  task_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  priority INT NOT NULL DEFAULT 100,
  total_count INT NOT NULL DEFAULT 0,
  success_count INT NOT NULL DEFAULT 0,
  failed_count INT NOT NULL DEFAULT 0,
  retry_count INT NOT NULL DEFAULT 0,
  scheduled_at DATETIME,
  started_at DATETIME,
  finished_at DATETIME,
  next_retry_at DATETIME,
  error_message TEXT,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_task_no (task_no),
  KEY idx_task_schedule (task_status, priority, scheduled_at),
  KEY idx_task_type (task_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_collect_task_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id BIGINT NOT NULL,
  log_level VARCHAR(12) NOT NULL,
  stage VARCHAR(50),
  message TEXT,
  request_url VARCHAR(1000),
  http_status INT,
  duration_ms BIGINT,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_task_log (task_id, created_at),
  CONSTRAINT fk_task_log_task FOREIGN KEY (task_id) REFERENCES gh_collect_task(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_system_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  config_key VARCHAR(100) NOT NULL,
  config_value TEXT,
  value_type VARCHAR(20) NOT NULL DEFAULT 'STRING',
  description VARCHAR(300),
  is_secret TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_github_rate_limit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  resource_bucket VARCHAR(30) NOT NULL,
  remaining_count INT,
  limit_count INT,
  reset_at DATETIME,
  paused_until DATETIME,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rate_bucket (resource_bucket)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO gh_category(category_key, category_name, description, sort_no) VALUES
('ai', '人工智能', '模型、Agent、机器学习与 AI 工具', 1),
('frontend', '前端开发', 'Web、UI、组件库与前端工程化', 2),
('backend', '后端开发', '服务端框架、API 与中间件', 3),
('developer-tools', '开发工具', 'IDE、CLI、调试与效率工具', 4),
('data', '数据与分析', '数据库、数据工程与分析工具', 5),
('devops', 'DevOps 与云原生', '容器、编排、CI/CD 与云平台', 6),
('languages', '编程语言', '语言、编译器与运行时', 7),
('security', '安全', '应用安全、隐私与防护', 8),
('other', '其他', '未能稳定归类的项目', 99);

INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'llm', 10, 1.0 FROM gh_category WHERE category_key='ai';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'machine-learning', 10, 1.0 FROM gh_category WHERE category_key='ai';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'KEYWORD', 'agent', 60, 0.9 FROM gh_category WHERE category_key='ai';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'vue', 10, 1.0 FROM gh_category WHERE category_key='frontend';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'react', 10, 1.0 FROM gh_category WHERE category_key='frontend';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'LANGUAGE', 'TypeScript', 30, 0.8 FROM gh_category WHERE category_key='frontend';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'spring-boot', 10, 1.0 FROM gh_category WHERE category_key='backend';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'KEYWORD', 'api', 70, 0.8 FROM gh_category WHERE category_key='backend';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'cli', 10, 1.0 FROM gh_category WHERE category_key='developer-tools';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'KEYWORD', 'developer tool', 60, 0.9 FROM gh_category WHERE category_key='developer-tools';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'database', 10, 1.0 FROM gh_category WHERE category_key='data';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'kubernetes', 10, 1.0 FROM gh_category WHERE category_key='devops';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'docker', 10, 1.0 FROM gh_category WHERE category_key='devops';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'compiler', 10, 1.0 FROM gh_category WHERE category_key='languages';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'TOPIC', 'security', 10, 1.0 FROM gh_category WHERE category_key='security';
INSERT IGNORE INTO gh_category_rule(category_id, rule_type, rule_value, priority, weight)
SELECT id, 'KEYWORD', 'vulnerability', 60, 0.9 FROM gh_category WHERE category_key='security';

INSERT IGNORE INTO gh_system_config(config_key, config_value, value_type, description, is_secret) VALUES
('collector.searchIntervalMinutes', '180', 'INTEGER', '新项目与 Trending 采集间隔（分钟）', 0),
('collector.maxRequestsPerTask', '60', 'INTEGER', '单个采集任务最大请求数', 0),
('collector.allStarsMinStars', '1000', 'INTEGER', '收藏总榜 Star 阈值', 0),
('collector.newRepoMinStars', '10', 'INTEGER', '新项目榜 Star 阈值', 0),
('collector.newRepoWindowDays', '30', 'INTEGER', '新项目默认时间窗口', 0),
('collector.trendingLanguages', '[""]', 'JSON', 'Trending 语言切片，空字符串代表全语言', 0),
('collector.candidateRotationDays', '7', 'INTEGER', '低优先级候选仓库轮转周期', 0),
('ranking.retentionDays', '30', 'INTEGER', '榜单快照保留天数', 0);
