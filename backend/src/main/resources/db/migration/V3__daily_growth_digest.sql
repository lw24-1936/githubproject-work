CREATE TABLE IF NOT EXISTS gh_daily_digest (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  digest_date DATE NOT NULL,
  period_key VARCHAR(10) NOT NULL DEFAULT '7D',
  status VARCHAR(20) NOT NULL DEFAULT 'READY',
  item_count INT NOT NULL DEFAULT 0,
  calculated_at DATETIME NOT NULL,
  delivery_status VARCHAR(24) NOT NULL DEFAULT 'NOT_CONFIGURED',
  delivery_message VARCHAR(500),
  pushed_at DATETIME,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_daily_digest_date (digest_date),
  KEY idx_daily_digest_latest (digest_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS gh_daily_digest_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  digest_id BIGINT NOT NULL,
  repository_id BIGINT NOT NULL,
  rank_position INT NOT NULL,
  full_name VARCHAR(255) NOT NULL,
  html_url VARCHAR(500) NOT NULL,
  description TEXT,
  primary_language VARCHAR(100),
  stars_count BIGINT NOT NULL DEFAULT 0,
  growth_7d BIGINT NOT NULL,
  topics_json JSON NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_digest_rank (digest_id, rank_position),
  KEY idx_digest_growth (digest_id, growth_7d),
  CONSTRAINT fk_digest_item_digest FOREIGN KEY (digest_id) REFERENCES gh_daily_digest(id) ON DELETE CASCADE,
  CONSTRAINT fk_digest_item_repo FOREIGN KEY (repository_id) REFERENCES gh_repository(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

