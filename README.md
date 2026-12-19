<div align="center">

# OpenRadar

**看懂 GitHub 开源项目为什么增长。**

面向开发者的开源项目发现、榜单分析与每日增长简报平台。

[功能截图](#功能截图) · [快速开始](#快速开始) · [密钥配置](#api-与密钥配置) · [架构设计](docs/ARCHITECTURE.md) · [运维手册](docs/OPERATIONS.md)

![Java](https://img.shields.io/badge/Java-17%2B-2f6feb?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6db33f?style=flat-square)
![Vue](https://img.shields.io/badge/Vue-3-42b883?style=flat-square)
![TypeScript](https://img.shields.io/badge/TypeScript-6-3178c6?style=flat-square)
![MySQL](https://img.shields.io/badge/MySQL-8+-4479a1?style=flat-square)
![Redis](https://img.shields.io/badge/Redis-7+-dc382d?style=flat-square)

</div>

![OpenRadar 首页](docs/screenshots/home.png)

## 项目简介

OpenRadar 不是 GitHub Trending 的简单副本。它持续采集 GitHub 公开仓库信息、Trending 页面周期热度和官方 Star History，将“长期累计 Star”“新项目表现”“短期页面热度”“真实窗口增长”拆成四套独立口径，并明确标注每个数字的来源、统计时间和覆盖状态。

平台提供四类榜单、项目搜索与筛选、详情趋势图、每日近 7 天增长 Top 10 简报、后台采集任务、分类规则和带签名的 Webhook 推送，适合用于：

- 发现值得关注的新工具、框架和开源项目；
- 比较项目的长期影响力与近期真实增长；
- 跟踪技术生态变化，沉淀可复算的历史数据；
- 为技术团队、内容选题或投研工作提供每日开源简报。

## 功能截图

### 每日增长简报

每天从**官方 Star History 覆盖完整**的项目中固化近 7 天增长 Top 10。简报既可站内展示，也可通过 Webhook 推送到团队渠道。

| 桌面端 | 移动端 |
| --- | --- |
| ![每日增长 Top 10 桌面端](docs/screenshots/daily-digest.png) | ![每日增长 Top 10 移动端](docs/screenshots/daily-digest-mobile.png) |

### 榜单与项目详情

| 收藏总榜 | 长描述展开 |
| --- | --- |
| ![收藏总榜](docs/screenshots/ranking-all-stars.png) | ![收藏总榜长描述展开](docs/screenshots/ranking-expanded-description.png) |

长介绍默认单行收起，仅内容实际溢出时显示“展开介绍”，用户可按项目展开或收起。桌面端使用紧凑表格，移动端自动切换为信息卡片。

![项目详情与 Star 趋势](docs/screenshots/repository-detail.png)

项目详情展示当前 Star、Fork、官方 7 天与 30 天增长，以及按日展开的 Star 趋势。缺失日期不会自动补 0，覆盖不足时界面会明确提示。

### 管理端

![OpenRadar 数据工作台](docs/screenshots/admin-overview.png)

管理工作台提供仓库与任务概况、GitHub API 配额、采集任务触发/重试/取消、脱敏日志、分类规则和系统配置。

<details>
<summary>查看更多榜单截图</summary>

| 新项目榜 | 一周热度榜 | 真实增长榜 |
| --- | --- | --- |
| ![新项目榜](docs/screenshots/ranking-new-repos.png) | ![一周热度榜](docs/screenshots/ranking-trending-weekly.png) | ![真实增长榜](docs/screenshots/ranking-star-growth.png) |

</details>

## 核心功能

### 四类榜单，四个独立问题

| 榜单 | 回答的问题 | 数据来源 | 排名指标 |
| --- | --- | --- | --- |
| 收藏总榜 | 哪些项目长期积累了最多关注？ | GitHub Search API | 当前累计 Star |
| 新项目榜 | 最近创建的项目中，哪些已经获得早期关注？ | GitHub Search API | 当前累计 Star；按创建时间窗过滤 |
| 一周热度榜 | GitHub Trending 本周展示了哪些热门项目？ | Trending Weekly 页面 | 页面展示的 `stars this week` |
| 真实增长榜 | 哪些项目在指定窗口内获得了最多真实新增 Star？ | 官方 Star History | 完整窗口内官方日增量求和 |

四类榜单不会复用同一个排序字段：

- Trending 周热度与 Star History 日增量分开存储；
- 解析不到周增量时不会拿总 Star 代替；
- 快照差分只可作为估算，不进入真实增长榜；
- 部分周缺失或日值校验异常时标记覆盖不完整，不伪装为精确数据。

### 每日增长 Top 10 与 Webhook 推送

- 默认每天 `00:15（Asia/Shanghai）` 运行，可由 `DAILY_DIGEST_CRON` 调整；
- 先重算真实增长榜，再固化最多 10 个官方历史数据完整的项目；
- 简报项目字段保存为快照，后续 Star、描述或项目名变化不会改写历史；
- 同一天已成功推送时，定时任务自动跳过，避免重复消息；
- 管理员可在补数后选择“强制重新生成并发送”；
- 配置 Webhook 密钥后，请求携带 `X-OpenRadar-Signature: sha256=<hmac>`；
- 未配置 Webhook 时仍会生成并发布站内简报，不会伪造“已推送”状态。

公开接口：

```http
GET /api/v1/digests/latest
GET /api/v1/digests/{yyyy-MM-dd}
```

### 搜索、筛选与趋势分析

- 搜索平台已收录仓库的 Owner、项目名和描述；
- 按分类、语言、Fork/Archived 状态组合筛选；
- 排序、筛选和分页状态同步到 URL，支持分享与浏览器前进/后退；
- 收藏榜长介绍按需展开，移动端使用卡片布局；
- ECharts 趋势图支持 30/90/180 天与全部历史，以及每日新增/累计值切换；
- 展示数据来源、最后更新时间和覆盖完整性。

### 可靠采集与任务调度

- Search API 支持 Star 区间与创建日期递归切分；
- 单个 Search 查询最多读取 10 页，超过 GitHub 1000 条边界时明确标记完整性；
- Redis 分布式限流、暂停、任务锁与版本化缓存；
- 任务状态覆盖 `PENDING`、`RUNNING`、`SUCCESS`、`PARTIAL_SUCCESS`、`FAILED`、`CANCELLED`；
- 采集日志按阶段记录，Authorization、Cookie、Token 和 Webhook 密钥不会写入日志；
- 应用重启后会把中断任务标记为失败，允许管理员显式重试。

### 安全与权限

- GitHub PAT 只保存在后端环境变量、部署平台 Secret 或加密后的数据库配置中；
- 管理端数据库中的 GitHub Token 使用 AES-GCM 加密，接口只返回掩码；
- 管理 API 使用独立的 `X-Admin-Token`，前端只保存在当前页面内存；
- 外部仓库描述与 Topic 均按文本转义，不直接渲染 HTML；
- `.env`、真实密钥、数据库备份和私有证书均不应进入 Git。

仓库维护者还应开启 GitHub Secret Scanning / Push Protection，并在本地或 CI 中配合 Gitleaks、TruffleHog 等扫描工具。

完整的 Token 获取、权限范围、生成命令与泄露处置见 [密钥与配置指南](docs/CONFIGURATION.md)。

## 技术架构

```mermaid
flowchart LR
    GH[GitHub Search / Trending / Star History] --> COL[Collectors]
    COL --> TASK[Task Queue · Retry · Distributed Lock]
    TASK --> DB[(MySQL 8<br/>Facts · History · Snapshots)]
    TASK --> REDIS[(Redis 7<br/>Rate Limit · Cache · Lock)]
    DB --> RANK[Ranking Engine]
    RANK --> API[REST API]
    RANK --> DIGEST[Daily Digest · Webhook]
    REDIS --> API
    API --> WEB[Vue 3 Web]
    DIGEST --> HOOK[Webhook Receiver]
```

### 技术栈

| 层级 | 技术 | 用途 |
| --- | --- | --- |
| 前端 | Vue 3、TypeScript、Vite、Pinia、Vue Router | 响应式 Web 应用 |
| 图表与交互 | ECharts、Element Plus 按需样式 | 趋势图、消息和确认框 |
| 后端 | Java 17+、Spring Boot 3.3、MyBatis-Plus | REST API、调度与采集 |
| 数据存储 | MySQL 8、Flyway | 事实表、历史数据、迁移 |
| 缓存与协调 | Redis 7 | 缓存、限流、分布式锁 |
| 外部采集 | GitHub REST API、Jsoup | 仓库、History、Trending HTML |
| 部署 | Docker Compose、Nginx | 前后端与基础服务编排 |
| 文档 | springdoc-openapi | Swagger UI 与 OpenAPI JSON |

架构细节和数据口径见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 快速开始

### 环境要求

| 工具 | 建议版本 |
| --- | --- |
| Java | 17 或 21 |
| Maven | 3.9+ |
| Node.js / npm | Node.js 20+ / npm 10+ |
| MySQL | 8.0+ |
| Redis | 7+ |
| Docker（可选） | Docker Desktop 或 Docker Engine + Compose v2 |

### 方式一：Docker Compose

1. 克隆仓库：

   ```bash
   git clone https://github.com/lw24-1936/githubproject-work.git
   cd githubproject-work
   ```

2. 创建本地环境文件：

   ```bash
   cp .env.example .env
   ```

3. 编辑 `.env`，至少设置数据库密码、Redis 密码、管理令牌和加密密钥。GitHub Token 配置见下文。

4. 构建并启动：

   ```bash
   docker compose up -d --build
   ```

5. 访问：

   - Web：<http://localhost>
   - 健康检查：<http://localhost:8080/api/v1/health>
   - Swagger UI：<http://localhost:8080/swagger-ui.html>

6. 停止服务：

   ```bash
   docker compose down
   ```

MySQL 与 Redis 数据保存在 Compose 命名卷中；`docker compose down` 默认不会删除数据卷。

### 方式二：本地开发

本地启动脚本面向 PowerShell，需要先准备可连接的 MySQL 与 Redis。

```powershell
git clone https://github.com/lw24-1936/githubproject-work.git
Set-Location .\githubproject-work
Copy-Item .env.example .env
# 编辑 .env，填入本地 MySQL、Redis 和 GitHub 配置

.\scripts\start-backend.ps1
```

新开一个终端：

```powershell
.\scripts\start-frontend.ps1
```

常用入口：

| 服务 | 地址 |
| --- | --- |
| 前端 | <http://localhost:5173> |
| 管理工作台 | <http://localhost:5173/admin> |
| 后端 API | <http://localhost:8080/api/v1> |
| OpenAPI | <http://localhost:8080/swagger-ui.html> |
| 健康检查 | <http://localhost:8080/api/v1/health> |

## API 与密钥配置

> [!IMPORTANT]
> 真实 Token、密码、Webhook Secret 和加密密钥不能上传到 GitHub。只提交 `.env.example` 中的空值或占位符。`.env` 已被 `.gitignore` 排除。

### 需要配置的变量

| 变量 | 是否必需 | 获取/生成方式 | 说明 |
| --- | --- | --- | --- |
| `GITHUB_TOKEN` | 强烈建议 | 在 GitHub 个人设置中创建只读 Fine-grained PAT | 提高 API 配额并访问所需公开数据；不得使用写权限 |
| `GITHUB_API_VERSION` | 否 | 使用项目默认值 | 默认 `2026-03-10` |
| `DB_PASSWORD` | 是 | 由数据库管理员或云数据库控制台设置 | 不要使用示例密码或默认空密码 |
| `REDIS_PASSWORD` | 建议 | 本地随机生成，或从 Redis 服务商获取 | Access Key 类型凭据只放在后端 |
| `ADMIN_TOKEN` | 是 | 自行生成至少 32 字节随机值 | 仅用于登录管理端，不是 GitHub Token |
| `RADAR_ENCRYPTION_KEY` | 保存数据库 Token 时必需 | 自行生成并妥善备份 | 用于加密管理端保存的 GitHub Token |
| `DAILY_DIGEST_WEBHOOK_URL` | 否 | 由目标消息平台或自建接收端提供 | 包含 Key/Token 的 URL 视为密钥 |
| `DAILY_DIGEST_WEBHOOK_SECRET` | 建议 | 与接收端共享的 HMAC 随机密钥 | 用于验证推送请求未被篡改 |
| `GITHUB_WEB_PROXY` | 否 | 由网络管理员提供固定代理地址 | 仅在运行环境必须经代理访问 `github.com` 时使用 |

### 如何获取 GitHub PAT

1. 登录 GitHub，打开 [Fine-grained personal access tokens](https://github.com/settings/personal-access-tokens/new)。
2. 选择 `Resource owner`、有效期和用途说明。
3. `Repository access` 仅选择实际需要的公开仓库范围，不要无必要选择全部组织仓库。
4. 权限遵循最小化原则：
   - 只开放公开仓库元数据所需的只读权限；
   - 首先使用 `Metadata: Read-only` 验证 `/rate_limit`；
   - 如果 GitHub 对 Search 或 Star History 端点要求额外权限，只按官方端点说明增加对应的只读权限；
   - 不要授予 `Contents: Read and write`、`Administration`、`Packages` 等本项目不需要的写权限。
5. 创建后立即写入本地 `.env` 或部署平台的 Secret，不要粘贴到 Issue、截图、聊天记录、前端环境变量或源码。
6. 在本地 `.env` 中配置：

   ```env
   GITHUB_TOKEN=replace_with_your_read_only_token
   GITHUB_API_VERSION=2026-03-10
   ```

如果 GitHub 返回权限不足，请根据具体端点响应和官方文档调整只读权限，不要用高权限 Token 直接覆盖问题。

### 生成管理令牌与加密密钥

在 PowerShell 7 中生成随机值：

```powershell
[Convert]::ToHexString(
  [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
).ToLowerInvariant()
```

在 Bash/OpenSSL 中：

```bash
openssl rand -hex 32
```

分别为 `ADMIN_TOKEN` 和 `RADAR_ENCRYPTION_KEY` 生成不同随机值。`RADAR_ENCRYPTION_KEY` 丢失后，无法解密此前保存到数据库的 GitHub Token；环境变量中的 `GITHUB_TOKEN` 不受该加密密钥影响。

### 本地 `.env` 示例

下面的值全部是占位符，不能直接用于生产：

```env
DB_HOST=localhost
DB_PORT=3306
DB_NAME=github_radar
DB_USERNAME=root
DB_PASSWORD=replace-with-a-strong-database-password

REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=replace-with-a-strong-redis-password
REDIS_DATABASE=0

GITHUB_TOKEN=replace_with_your_read_only_token
GITHUB_API_VERSION=2026-03-10

ADMIN_TOKEN=replace-with-an-independent-random-token
RADAR_ENCRYPTION_KEY=replace-with-a-separate-32-byte-random-key
PUBLIC_WEB_URL=http://localhost:5173
```

完整变量、Webhook 签名、部署平台 Secret 和泄露处置见 [docs/CONFIGURATION.md](docs/CONFIGURATION.md)。

## API 概览

完整接口和请求模型请访问运行后的 Swagger UI，或在 OpenAPI JSON 中查看。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| `GET` | `/api/v1/dashboard/overview` | 首页概览与四类榜单 Top 1 |
| `GET` | `/api/v1/rankings/{type}` | 四类榜单分页、筛选与排序 |
| `GET` | `/api/v1/repositories/search` | 搜索平台已收录仓库 |
| `GET` | `/api/v1/repositories/{owner}/{repo}` | 项目详情与官方增长指标 |
| `GET` | `/api/v1/repositories/{owner}/{repo}/star-history` | 官方 Star History |
| `GET` | `/api/v1/digests/latest` | 最新每日增长简报 |
| `GET` | `/api/v1/digests/{date}` | 指定日期简报 |
| `GET` | `/api/v1/categories` | 分类列表 |
| `GET` | `/api/v1/system/data-status` | 榜单数据状态 |
| `GET` | `/api/v1/health` | MySQL、Redis 与服务健康状态 |

管理接口统一位于 `/api/v1/admin/**`，请求头必须包含 `X-Admin-Token`。公开页面不会收到 GitHub Token 或管理令牌。

## 项目结构

```text
.
├── backend/
│   ├── src/main/java/com/openradar/
│   │   ├── collector/       GitHub、Trending、History、限流和任务
│   │   ├── ranking/         四类榜单计算与查询
│   │   ├── digest/          每日 Top 10 与 Webhook
│   │   ├── repository/      仓库、分类、快照
│   │   ├── admin/           配置、密钥与运行总览
│   │   └── api/             公共与管理 REST API
│   └── src/main/resources/
│       └── db/migration/    Flyway V1–V3 迁移
├── frontend/
│   └── src/
│       ├── views/           首页、榜单、详情、搜索、管理端
│       ├── components/      趋势图、仓库条目、状态组件
│       ├── api/             类型化请求封装
│       └── style.css        编辑部式响应式视觉系统
├── docs/                    架构、配置、运维与截图
├── scripts/                 PowerShell 启动和验证脚本
├── compose.yaml
└── .env.example
```

## 测试与质量检查

```powershell
.\scripts\verify.ps1
```

脚本会执行：

- 后端 `mvn test`；
- 前端 `vue-tsc` 类型检查；
- 前端生产构建。

已覆盖的关键测试包括：

- 1000 条 Search 边界、不可再分区间与日期区间覆盖；
- Trending `stars this week` 解析和缺失值禁用排名；
- Star History 7/30 天窗口、缺失日期与异常周校验；
- Webhook HMAC-SHA256 签名向量；
- 桌面端与 390px 移动端浏览器布局；
- 榜单筛选 URL 同步、详情图表、管理端登录和长描述展开/收起。

## 部署与运维

- Docker Compose 与 Nginx 配置位于仓库根目录；
- 首次启动由 Flyway 自动创建或升级数据库结构；
- 生产环境建议把密钥注入 Secret Manager、Kubernetes Secret 或部署平台环境变量；
- MySQL 与 Redis 不应直接暴露公网；
- 定时采集默认关闭，确认配额和覆盖范围后再设置 `COLLECTOR_SCHEDULING_ENABLED=true`；
- 每日简报推送默认开启，但只有配置 `DAILY_DIGEST_WEBHOOK_URL` 后才会向站外发送。

更完整的任务、备份、限流、监控与故障处理见 [docs/OPERATIONS.md](docs/OPERATIONS.md)。

## 已知限制

- GitHub Search 单查询最多返回 1000 条；无法继续切分时保留稳定 Top N 并标记不完整；
- Trending 页面结构变化时任务会失败并保留原因，不会猜测周期增量；
- 真实增长榜只使用覆盖完整的官方历史数据，项目不足时不会用估算值补位；
- V1 使用部署级管理令牌，不含用户注册、RBAC 或 GitHub OAuth；
- 当前开发环境没有 Docker，Compose 与容器文件尚未在开发机实跑；本地代码、真实 MySQL/Redis 和 GitHub 采集已验收；
- 仓库暂未声明 `LICENSE`。如需公开分发或接受外部贡献，请由维护者补充合适的许可证。

## 贡献与安全

欢迎通过 Issue 报告问题和提出功能建议。提交 Pull Request 前请：

1. 不提交任何真实密钥、Token、数据库密码或 Webhook Secret；
2. 新增采集或排名逻辑时同步补充数据口径测试；
3. 运行 `.\scripts\verify.ps1`；
4. 在 PR 说明中写清数据来源、统计窗口和覆盖策略。

如果误提交了密钥，仅删除文件并不安全：应立即吊销或轮换密钥，清除 Git 历史中的敏感内容，并检查相关日志和部署环境。

## 更多文档

- [密钥与配置指南](docs/CONFIGURATION.md)
- [架构与数据口径](docs/ARCHITECTURE.md)
- [采集、部署与运维](docs/OPERATIONS.md)
- [实施与验收报告](docs/IMPLEMENTATION_REPORT.md)

