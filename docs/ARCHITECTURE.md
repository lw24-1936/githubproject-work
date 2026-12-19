# 架构与数据口径

## 模块调用链

```text
GitHub Search ─┐
Trending HTML ─┼─> Collector ─> 任务/限流/日志 ─> MySQL 事实表
Star History ──┘                                  │
                                                   ▼
公共/管理 API <─ Redis 版本化缓存 <─ Ranking Engine / 查询服务
      │
      ▼
Vue Web：首页 / 榜单 / 详情 / 搜索 / 管理端
```

后端包名为 `com.openradar`：

- `collector.github`：GitHub REST 客户端，统一 API 版本、Token、超时与响应大小。
- `collector.limiter`：Search/Core/Web 资源桶；Redis 固定窗口与暂停键，多实例共享。
- `collector.search`：递归区间规划、Search 分页和仓库标准化。
- `collector.trending`：HTML 客户端、Jsoup 解析器、周期快照。
- `collector.history`：官方周边界解析、日展开、覆盖校验与窗口计算。
- `collector.task`：异步入队、分布式锁、状态机、日志和重启恢复。
- `ranking`：四类榜单计算和公共查询，不引用快照估算字段。
- `repository/category`：仓库、Topic、快照、分类优先级与手工覆盖。
- `admin`：配置掩码、AES-GCM 密钥和运行总览。
- `api.publicapi/adminapi`：统一响应、分页、参数校验与访问隔离。

前端视图与组件位于 `frontend/src/views` 和 `components`。前台使用轻量原生控件；只有 Toast 与确认弹窗使用 Element Plus 的按需样式。详情 ECharts 按需注册折线图和 SVG 渲染器。

## 数据库事实分层

| 事实层 | 表 | 用途 |
|---|---|---|
| 当前仓库状态 | `gh_repository`, `gh_repo_topic`, `gh_repo_snapshot` | 名称、描述、语言、当前 Star/Fork、元数据时间 |
| 分类结果 | `gh_category`, `gh_category_rule`, `gh_repo_category` | 单主分类及匹配依据 |
| Trending 周期页面 | `gh_trending_snapshot` | `period_stars`、页面文本、语言切片、解析状态与抓取时间 |
| 官方历史 | `gh_star_history_week`, `gh_star_history_day` | 原始周数组、校验摘要、展开后的每日增量 |
| 候选调度 | `gh_candidate_pool` | 来源并集、P0/P1/P2、上次与下次同步 |
| 派生排名 | `gh_ranking_snapshot` | 每次计算的不可变批次、名次、指标、覆盖 |
| 每日增长简报 | `gh_daily_digest`, `gh_daily_digest_item` | 每日 7 天增长 Top 10 的项目字段与投递状态快照 |
| 运行状态 | `gh_collect_task`, `gh_collect_task_log`, `gh_system_config`, `gh_github_rate_limit` | 任务、脱敏日志、配置和配额 |

`github_repo_id` 是跨改名的稳定身份，`full_name` 可更新。榜单主键使用 `category_id=0` 表示“全分类”全局榜单，避免 MySQL 唯一索引中 `NULL` 不参与唯一约束造成重复批次。

## 四类榜单

| 榜单 | 周期键 | 唯一事实来源 | 排序值 | 过滤/覆盖 |
|---|---|---|---|---|
| `ALL_STARS` | `ALL` | `gh_repository.stars_count` | 当前 Star 降序、更新时间降序 | 活跃、非 Fork/Archived/Disabled、Star 阈值 |
| `NEW_REPOS` | `7D/30D/90D` | 当前 Star + `github_created_at` | 当前 Star 降序、创建时间降序 | 时间窗口内创建 |
| `TRENDING_WEEKLY` | `7D` | 最新抓取带内 `parse_status=SUCCESS` 的 `period_stars` | 周增量降序 | 无周增量的行永不进入 |
| `STAR_GROWTH` | `7D/30D` | `gh_star_history_day` | 完整窗口内日值求和降序 | 覆盖必须完整；快照差分不引用 |

所有 API 的 `dataSource`、`dataCoverage`、`updatedAt` 都来自榜单批次或历史响应，不根据页面标题推断。

## Search 1000 条边界

规划器接收闭区间。探测查询超过 1000 条时递归二分：

1. Star 区间使用 `(min,max)` 闭区间，子区间为 `[min,mid]` 与 `[mid+1,max]`，不重叠且不漏值。
2. 日期区间同理拆为前后连续日期。
3. 当 `min==max` 或单日仍超过 1000 条时，只取稳定 Top 1000 并把叶子标记 `complete=false`，任务日志记录限制。
4. 实际写入以 `github_repo_id` upsert；边界即使重叠也不会产生主数据重复。

## Trending 解析

CSS 选择器集中在 `TrendingParser`。只匹配明确的 `stars this week`；`stars today` 或只有总 Star 时保存 `period_text`、`period_stars=null`、`parse_status=PARTIAL`。页面完全没有仓库行时抛出 `NO_ARTICLES`，任务失败并保留诊断阶段，不把空页面当成“今日没有热门项目”。

## Star History 校验

`StarHistoryIngestor` 以 `week` 的 UTC 时间戳定位周边界，`days[0..6]` 展开为连续自然日。以下任一条件将周/日标记异常或部分：

- `days` 不是 7 项；
- 有负数；
- `sum(days) != total`。

榜单计算器要求请求窗口内每一个日期都存在、覆盖为 `COMPLETE`。缺失日期不会补 0；周异常不会静默覆盖原始 JSON。周表同时保存 API 版本、抓取时间、校验信息和原始 JSON 的 SHA-256。

## 缓存一致性

公开榜单缓存键包含该榜单/周期最新 `calculated_at` 的 epoch 版本；首页键包含最新榜单、仓库与 Trending 快照版本；仓库详情/历史键包含仓库更新、历史抓取与最近榜单计算版本。因此后台重算后自然切换新键，不需要全局扫描删除 Redis。

## 每日增长简报

`DAILY_DIGEST` 每天先重算 `STAR_GROWTH/7D`，仅读取覆盖完整的前 10 名，并把当天的名称、描述、语言、Star、增长值和 Topics 复制到简报项目表。公开页读取快照，因此历史简报不会随后续仓库数据变化。投递状态区分 `PENDING`、`DELIVERED`、`NOT_CONFIGURED`、`FAILED`；同日已送达时定时任务幂等跳过，管理员强制触发才可以更正重发。

## 安全边界

- `GITHUB_TOKEN` 不进入前端；请求头只在后端组装。
- 管理端配置中的 Token 字段使用 `RADAR_ENCRYPTION_KEY` 派生 AES-256-GCM 密钥，随机 nonce，数据库前缀 `enc:v1:`。
- 日志入库前去除 Bearer、Authorization、Cookie 模式；请求 URL 去掉查询串。
- `/api/v1/admin/**` 由 `X-Admin-Token` 常量时间比较保护；没有配置 `ADMIN_TOKEN` 时全部拒绝。
- Vue 不调用 `v-html`；仓库描述、Topic、错误消息都按文本转义。
- 外部链接统一 `target="_blank" rel="noopener noreferrer"`。

