# OpenRadar

GitHub 开源项目发现、四类榜单与趋势分析平台。项目按设计文档 V1 实现：把“当前 Star、Trending 周热度、官方历史日增量、快照估算”分开存储与计算，每个排名都能说明来源、时间和覆盖状态。

## 已实现

- 四类独立榜单：收藏总榜（当前 Star）、新项目榜（自然时间窗口内创建项目按当前 Star）、一周热度榜（Trending `stars this week`）、真实增长榜（官方 Star History 日增量求和）。
- Search API 递归 Star/日期区间切分，单查询最多 10 页；无法继续细分的边界明确标记不完整，不宣称全量覆盖。
- Trending HTML + Jsoup 解析；缺失周增量时只保存原始文本，不拿总 Star 代替。
- Star History 周数据原样保存、日数据展开、`total` 与 `days` 校验、7/30 天完整窗口计算；缺失或异常日期不补零。
- MySQL 8 数据模型、Flyway 迁移、仓库/Topic/快照/分类规则/候选池/榜单快照/任务/日志/限流状态。
- Redis 分布式限流、暂停、任务锁、版本化缓存；Redis 暂时不可用时退化为进程内限流与无缓存。
- GitHub Token 优先读环境变量；管理端可写入数据库的 Token 使用 AES-GCM 加密，接口只返回掩码。
- 公共 API、管理 API 与 OpenAPI；管理 API 使用独立的 `X-Admin-Token` 鉴权。
- Vue 3 响应式站点：首页、四类榜单、项目详情与 ECharts 趋势、平台搜索、管理端。
- 编辑部式浅色界面、桌面/移动端布局、URL 筛选状态、空/加载/错误/部分数据状态、减少动效支持。
- 每日增长简报：每天固化近 7 天官方 Star 增长 Top 10，站内首页展示，并可通过带 HMAC-SHA256 签名的 Webhook 推送；同一天定时任务默认不重复发送。
- 收藏总榜长描述按单行收起，可按项目展开/收起，桌面表格与移动卡片保持一致。

## 目录

```text
backend/                 Spring Boot 3.3 + MyBatis-Plus + Flyway
frontend/                Vue 3 + TypeScript + Vite + Pinia + ECharts
docs/                    架构、运维、实施报告与页面截图
compose.yaml             生产式 Docker Compose
.env.example             环境变量模板（不含真实凭据）
```

## 本地启动

要求：

- Java 17+（本机以 Java 17 验收；容器与推荐生产运行时可使用 Java 21）
- Maven 3.9+
- Node.js 20+、npm 10+
- MySQL 8.0+、Redis 7+

1. 复制环境变量模板并填写真实值：

   ```powershell
   Copy-Item .env.example .env
   ```

2. 启动后端（首次启动会自动创建 `github_radar` 数据库并执行 Flyway）：

   ```powershell
   .\scripts\start-backend.ps1
   ```

3. 新终端启动前端：

   ```powershell
   .\scripts\start-frontend.ps1
   ```

4. 打开：

   - 前端：<http://localhost:5173>
   - 管理端：<http://localhost:5173/admin>
   - API 文档：<http://localhost:8080/swagger-ui.html>
   - 健康检查：<http://localhost:8080/api/v1/health>

`.env` 已被 `.gitignore` 排除。不要把真实 Token 或密码写入源码、README 或提交记录。

## Docker Compose

```powershell
Copy-Item .env.example .env
# 编辑 .env：至少设置 DB_PASSWORD、REDIS_PASSWORD、ADMIN_TOKEN、RADAR_ENCRYPTION_KEY
docker compose up -d --build
```

Web 入口为 <http://localhost>。Compose 中前端 Nginx 反代 `/api` 到后端；MySQL 与 Redis 不应对公网开放。当前开发机未安装 Docker，因此 Compose 文件做了静态审查，未在本机执行容器构建。

## 采集任务

后台定时采集默认关闭，避免首次部署在确认配额前自动大量请求。设置 `COLLECTOR_SCHEDULING_ENABLED=true` 后启用：

- 新项目 / Trending：每 3 小时错峰；
- Star History 候选轮转：每 6 小时；
- 榜单重算：每小时；
- 收藏总榜：每日。

也可在管理端“采集任务 → 手动触发”运行：

| 类型 | 说明 |
|---|---|
| `ALL_STARS_SEARCH` | 完整递归 Star 分段；运维自测可传 `{"topOnly":true,"maxPages":1}` 获取稳定 Top 100 |
| `NEW_REPOS_SEARCH` | 7/30/90 天日期分段；自测可用 `topOnly`，正式任务不传 |
| `TRENDING_WEEKLY` | 抓取并解析 weekly 页面，随后补齐仓库元数据 |
| `STAR_HISTORY` | 按候选池优先级轮转，`limit` 控制数量、`pages` 控制周数据页数 |
| `RANKING_RECALC` | 从原始事实表重新生成四类榜单快照 |
| `DAILY_DIGEST` | 生成并发布每日简报；`force=true` 可在补数后强制重发，否则当天已送达时跳过 |

默认 Search 串行间隔 2.1 秒、每分钟最多 30 次；Core 每分钟桶上限 5000 次/小时。响应头触发限制时写入 Redis 暂停键。`GITHUB_WEB_PROXY` 仅用于网络本身必须经由固定出站代理时抓取 `github.com` HTML，不支持代理池或身份轮换。

## 每日 Top 10 推送

每日简报默认在 `Asia/Shanghai` 时区 00:15 自动运行，可通过 `DAILY_DIGEST_ENABLED` 和 `DAILY_DIGEST_CRON` 调整。任务会先重算 7 天真实增长榜，再从官方 Star History 覆盖完整的项目中固化最多 10 个仓库的排名、增长值、描述和语言。

公开接口：

- `GET /api/v1/digests/latest`
- `GET /api/v1/digests/{yyyy-MM-dd}`

配置 `DAILY_DIGEST_WEBHOOK_URL` 后，每日简报会 POST 到目标 Webhook。请求体包含 `text` 摘要与结构化 `items`；配置 `DAILY_DIGEST_WEBHOOK_SECRET` 时，请求头 `X-OpenRadar-Signature: sha256=<hex>` 为请求体的 HMAC-SHA256。Webhook 未配置时简报仍会发布在站内。

## 验证

```powershell
cd backend
mvn test

cd ..\frontend
npm run build
```

本次交付在真实 MySQL 8.4 与 Redis 上完成迁移和健康检查，并用真实 GitHub 凭据采集了四类榜单。浏览器自动化验证覆盖首页、榜单筛选与 URL 同步、项目详情图表、平台搜索、管理端令牌进入且不写 `localStorage`，以及 390px 移动榜单无横向溢出。

## 页面截图

- [首页](docs/screenshots/home.png)
- [每日增长 Top 10 简报](docs/screenshots/daily-digest.png)
- [移动端每日简报](docs/screenshots/daily-digest-mobile.png)
- [收藏总榜](docs/screenshots/ranking-all-stars.png)
- [收藏总榜展开长描述](docs/screenshots/ranking-expanded-description.png)
- [新项目榜](docs/screenshots/ranking-new-repos.png)
- [一周热度榜](docs/screenshots/ranking-trending-weekly.png)
- [真实增长榜](docs/screenshots/ranking-star-growth.png)
- [项目详情与趋势图](docs/screenshots/repository-detail.png)
- [管理端总览](docs/screenshots/admin-overview.png)
- [移动端榜单](docs/screenshots/ranking-mobile.png)

## 已知限制

- 设计文档指定的原生 Trending/Star History 行为已按响应实现；页面结构改变或 GitHub 对某个 Token 不返回历史数据时，任务会保留失败原因并按口径排除数据，不伪造趋势。
- 新项目 Search 超过 1000 条时会递归切分日期；单日仍超过 1000 条时只能保留稳定 Top 1000 并标记不完整，这是 GitHub Search 的接口上限。
- V1 管理端只做部署级独立令牌鉴权，未建设用户/RBAC 系统；多管理员审计主体需在接入现有身份系统后补充。
- 删除/不可见仓库采用状态保留，不做物理清理；如需 GDPR/版权删除流程，应另建合规任务。
- 设计建议 Java 21；当前开发环境只有 Java 17，因此源码目标版本为 17，可运行在 Java 21 上。
- Flyway 版本对 MySQL 8.4 给出“高于已测试 8.1”的警告，本次真实迁移成功；生产建议固定数据库小版本或升级并验证 Flyway。

更多细节见 [架构与口径](docs/ARCHITECTURE.md)、[采集与运维](docs/OPERATIONS.md) 和 [实施报告](docs/IMPLEMENTATION_REPORT.md)。

