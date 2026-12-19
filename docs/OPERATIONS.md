# 采集、部署与运维

## 环境变量

| 变量 | 必需 | 说明 |
|---|---|---|
| `DB_HOST/PORT/NAME/USERNAME/PASSWORD` | 是 | MySQL 8，首次自动建库并迁移 |
| `REDIS_HOST/PORT/PASSWORD/DATABASE` | 是 | 分布式锁、限流、缓存 |
| `GITHUB_TOKEN` | 建议 | fine-grained PAT，仅后端使用；未设置时也可用管理端加密配置 |
| `GITHUB_API_VERSION` | 否 | 默认 `2026-03-10`，与设计文档一致 |
| `GITHUB_WEB_PROXY` | 否 | 仅 HTML `github.com` 请求的固定出站 HTTP 代理，如 `http://proxy:7890` |
| `ADMIN_TOKEN` | 是 | 管理端共享令牌；建议至少 32 字节随机值 |
| `RADAR_ENCRYPTION_KEY` | 写入数据库密钥时必需 | 至少 16 位；丢失后数据库密文无法解密 |
| `COLLECTOR_SCHEDULING_ENABLED` | 否 | 默认 `false`，确认配额后开启 |
| `APP_TIMEZONE` | 否 | 默认 `Asia/Shanghai`，只用于自然日窗口；存储仍是 UTC |
| `PUBLIC_WEB_URL` | 建议 | 简报 Webhook 中站内项目链接的前缀 |
| `DAILY_DIGEST_ENABLED` | 否 | 默认 `true`，每天生成站内简报并按需 Webhook 推送 |
| `DAILY_DIGEST_CRON` | 否 | 默认 `0 15 0 * * *`，使用 `APP_TIMEZONE` |
| `DAILY_DIGEST_TOP_N` | 否 | 默认 `10`，接口上限固定为 10 |
| `DAILY_DIGEST_WEBHOOK_URL` | 否 | 通用 JSON Webhook 地址；空值时只做站内发布 |
| `DAILY_DIGEST_WEBHOOK_SECRET` | 否 | HMAC-SHA256 签名密钥，不写入日志 |
| `DAILY_DIGEST_WEBHOOK_TIMEOUT_MS` | 否 | 默认 10 秒 |

## 任务状态

`PENDING → RUNNING → SUCCESS | PARTIAL_SUCCESS | FAILED`；待执行可转 `CANCELLED`。进程重启时遗留的 `PENDING/RUNNING` 会标记 `FAILED` 并写明“应用重启中断”，管理员可显式重试，避免幽灵任务永久占用同类型锁。

任务日志阶段包括：`START`、`PARTITION_PROBE`、`PARTITION_PLAN`、`SEARCH`、`TRENDING`、`HISTORY`、`RANKING`、`DIGEST`、`FINISH`、`FAILED`。日志不保存 Authorization 或 Webhook 密钥。

## 每日增长简报

- `DAILY_DIGEST` 是独立任务类型，默认每天执行，不受 GitHub Search 定时开关影响。
- 同一天已 `DELIVERED` 时，调度任务会跳过重复生成和发送，保证幂等。
- 管理员手动触发可勾选“即使今日已推送，也重新生成并发送”；用于补足 History 数据后的更正。
- Webhook 请求头含 `X-OpenRadar-Event: daily_digest`；配置密钥后含 `X-OpenRadar-Signature: sha256=<payload HMAC>`。
- 若完整覆盖的仓库不足 10 个，简报只发布真实可用项目，不拿部分数据或估算值补位；后续补数后可用强制重发更新。

## 限流与退避

- Search 本地严格串行，默认请求间隔 2.1 秒，Redis 分钟桶 30。
- 每个响应都会记录剩余配额/重置时间的可观测元数据。
- `Retry-After` 与 `x-ratelimit-reset` 会创建对应资源桶暂停键。
- Search 403/429/5xx 不会绕代理或轮换身份；任务失败后由管理员重试或下一调度周期重新尝试。
- Core 请求默认上限 5000/小时，不代表应耗尽配额；Star History 只轮转候选池。

## 建议运行顺序

1. 部署 MySQL/Redis，设置密钥，启动后端等待 Flyway 到最新版本。
2. 访问 `/api/v1/health` 确认数据库与 Redis 为 `UP`。
3. 管理端填入后端 Token 或使用 `GITHUB_TOKEN`。
4. 手动触发 `TRENDING_WEEKLY`、`NEW_REPOS_SEARCH`、较小 `limit` 的 `STAR_HISTORY`，检查任务日志。
5. 触发 `RANKING_RECALC`，确认四类榜单均有独立来源与更新时间。
6. 触发一次 `DAILY_DIGEST`，确认站内最新简报和 Webhook 送达状态。
7. 再开启定时采集。

## 备份

- 必备份：`gh_repository`, `gh_repo_topic`, `gh_repo_snapshot`, `gh_category*`, `gh_trending_snapshot`, `gh_star_history_*`, `gh_candidate_pool`, `gh_daily_digest*`。
- 可重建：`gh_ranking_snapshot`（通过 `RANKING_RECALC`）。
- 建议策略：MySQL 每日全量 + binlog；Redis 只保存可重建缓存、锁和短时限流，无需作为事实备份。
- `RADAR_ENCRYPTION_KEY` 与数据库备份分开保管；没有密钥的备份无法恢复数据库 Token。

## 监控与告警

管理总览提供仓库数、今日更新、History 覆盖、最近 Trending 成功、24h 任务成功率和响应头配额。生产应额外采集：

- `/actuator/health`、`/actuator/metrics`；
- 任务 `FAILED/PARTIAL_SUCCESS` 数量与最老 `PENDING` 时长；
- Search/Core 403/429 与暂停时长；
- Trending 解析失败、History 周异常比例；
- 四类榜单最后计算时间与计划延迟。

## 故障处理

| 现象 | 排查入口 | 处理 |
|---|---|---|
| 榜单为空但仓库存在 | 是否有最新 `gh_ranking_snapshot` | 手动 `RANKING_RECALC` |
| Trending failed 502 Timeout | 网络能否由 JVM 访问 github.com | 设置固定 `GITHUB_WEB_PROXY`；不要使用代理池规避限流 |
| History 404 | 任务日志和仓库状态 | 保持待复核；不改为快照估算 |
| 页面仍显示旧数据 | `calculated_at/fetched_at` 与 Redis 版本键 | 新批次自然产生新缓存键；检查 Redis 是否可用 |
| Token 保存提示缺少密钥 | 部署环境变量 | 配置 `RADAR_ENCRYPTION_KEY` 后重试 |
| Flyway MySQL 8.4 警告 | 启动日志 | 本次已成功验证；锁定版本或升级 Flyway 后复测 |

