# 密钥与配置指南

本文说明 OpenRadar 所需的 API 凭据、数据库密码、管理令牌和 Webhook Secret 如何获取、生成、配置及轮换。文档中的示例全部是占位符。

## 安全原则

- 只提交 `.env.example`，不提交 `.env`、`.env.local` 或任何真实密钥。
- 前端只能拿到同源 API 地址，不能拿到 `GITHUB_TOKEN`、数据库密码或 `ADMIN_TOKEN`。
- `GITHUB_TOKEN` 只允许出现在后端环境变量、部署平台 Secret 或后端加密配置中。
- 生产环境优先使用 Secret Manager、Kubernetes Secret、容器平台密钥管理或 CI/CD 受保护变量。
- 日志、Issue、Pull Request、截图、聊天记录和提交历史都可能长期留存，不应作为密钥传输渠道。
- 密钥按环境隔离：开发、测试、生产使用不同的数据库账号、管理令牌和 GitHub PAT。

## 变量总览

| 变量 | 必需性 | 来源 | 默认值/说明 |
| --- | --- | --- | --- |
| `DB_HOST` | 必需 | 数据库管理员或服务商 | 本地默认 `localhost` |
| `DB_PORT` | 可选 | 数据库服务 | 默认 `3306` |
| `DB_NAME` | 可选 | 自行命名 | 默认 `github_radar` |
| `DB_USERNAME` | 必需 | DBA 或服务商 | 示例不能用于生产 |
| `DB_PASSWORD` | 必需 | DBA 或服务商 | 不提交到 Git |
| `REDIS_HOST` | 必需 | 自建或 Redis 服务商 | 本地默认 `localhost` |
| `REDIS_PORT` | 可选 | Redis 服务 | 默认 `6379` |
| `REDIS_PASSWORD` | 推荐 | 自行生成或服务商 | 不提交到 Git |
| `REDIS_DATABASE` | 可选 | Redis 配置 | 默认 `0` |
| `GITHUB_TOKEN` | 强烈建议 | GitHub 个人设置 | Fine-grained PAT，仅后端使用 |
| `GITHUB_API_VERSION` | 可选 | GitHub API 版本头 | 默认 `2026-03-10` |
| `GITHUB_WEB_PROXY` | 可选 | 网络管理员 | 固定出站代理，不用于轮换身份 |
| `ADMIN_TOKEN` | 必需 | 自行生成 | 管理端访问令牌，至少 32 字节随机值 |
| `RADAR_ENCRYPTION_KEY` | 保存数据库 Token 时必需 | 自行生成并备份 | AES 密钥材料，建议 32 字节随机值 |
| `APP_TIMEZONE` | 可选 | 团队约定 | 默认 `Asia/Shanghai` |
| `PUBLIC_WEB_URL` | 推荐 | 实际站点地址 | 用于 Webhook 中的项目详情链接 |
| `DAILY_DIGEST_ENABLED` | 可选 | 布尔值 | 默认 `true` |
| `DAILY_DIGEST_CRON` | 可选 | Spring Cron | 默认 `0 15 0 * * *` |
| `DAILY_DIGEST_TOP_N` | 可选 | 整数 | 默认并最多使用 `10` |
| `DAILY_DIGEST_WEBHOOK_URL` | 可选 | 接收端提供 | 为空时只发布站内简报 |
| `DAILY_DIGEST_WEBHOOK_SECRET` | 推荐 | 与接收端共享 | HMAC-SHA256 签名密钥 |
| `DAILY_DIGEST_WEBHOOK_TIMEOUT_MS` | 可选 | 整数 | 默认 `10000` |
| `COLLECTOR_SCHEDULING_ENABLED` | 可选 | 布尔值 | 默认 `false`，确认配额后开启 |

## GitHub Token

### 推荐方式：Fine-grained PAT

官方入口：[GitHub Fine-grained personal access tokens](https://github.com/settings/personal-access-tokens/new)

1. 登录 GitHub，进入 **Settings → Developer settings → Personal access tokens → Fine-grained tokens**。
2. 点击 **Generate new token**，填写用途名称和到期时间。开发环境建议短期有效，生产环境建立固定轮换周期。
3. 选择 `Resource owner`。个人项目通常选择个人账号；组织仓库需确保组织允许 Fine-grained PAT。
4. `Repository access` 按实际范围选择。OpenRadar 读取公开仓库，不需要授予写代码或发布 Release 的权限。
5. 权限遵循只读和最小化：
   - 基础元数据使用 `Metadata: Read-only`；
   - 需要读取仓库公开内容或历史数据时，按端点要求增加 `Contents: Read-only`；
   - 不同 GitHub 端点对 Fine-grained PAT 的权限映射可能调整，应以 GitHub 当前官方端点文档为准；
   - 如果 Search 或 Star History 提示权限不足，只增加该端点明确要求的只读权限；
   - 不要授予仓库内容写入、Actions 写入、组织管理、包发布或成员管理权限。
6. 创建后立即复制到本地 `.env` 或部署平台 Secret。GitHub 页面不会再次展示完整 Token。

```env
GITHUB_TOKEN=replace_with_your_read_only_token
GITHUB_API_VERSION=2026-03-10
```

### 验证 Token

不要在命令行参数中直接粘贴 Token。先让环境变量在受控终端或部署环境中可用，再请求 GitHub：

```powershell
$headers = @{
  Authorization = "Bearer $env:GITHUB_TOKEN"
  Accept = "application/vnd.github+json"
  "X-GitHub-Api-Version" = "2026-03-10"
  "User-Agent" = "OpenRadar"
}

Invoke-RestMethod "https://api.github.com/rate_limit" -Headers $headers |
  Select-Object -ExpandProperty resources
```

响应应包含 `core` 与 `search` 配额。若返回 `401`，Token 无效或过期；若返回 `403` 且提示 Resource not accessible，请检查 Fine-grained PAT 的仓库范围与端点权限，不应直接改用高权限 Token。

### 未配置 GitHub Token

未配置时仍可调用部分 GitHub 公开接口，但匿名配额更低，尤其是 Search API，不适合持续采集。OpenRadar 会根据响应头暂停对应资源桶；Token 不是绕过限流的工具。

## 数据库与 Redis

数据库和 Redis 不是“GitHub API Key”：

- 本地 Docker Compose：由 `.env` 中的 `DB_PASSWORD`、`REDIS_PASSWORD` 初始化；
- 自建服务：由服务器管理员创建独立数据库账号和强密码；
- 云服务：从云控制台或 Secret Manager 获取连接地址和密码；
- 生产环境避免使用 `root` 和默认网络，优先创建仅访问 `github_radar` 的最小权限账号。

生产环境可以使用专用账号，例如：

```sql
CREATE DATABASE github_radar
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER 'openradar'@'%' IDENTIFIED BY '<STRONG_DATABASE_PASSWORD>';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
ON github_radar.* TO 'openradar'@'%';
```

实际网络来源可用 `'openradar'@'10.0.0.%'` 等形式进一步收窄。依赖后续迁移删除表或约束时，再按迁移需要增加权限，不要预先授予全局权限。

示例：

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
```

## 生成随机密钥

为 `ADMIN_TOKEN`、`RADAR_ENCRYPTION_KEY`、`REDIS_PASSWORD` 和 Webhook Secret 分别生成不同随机值。

PowerShell 7：

```powershell
[Convert]::ToHexString(
  [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
).ToLowerInvariant()
```

Bash/OpenSSL：

```bash
openssl rand -hex 32
```

## 管理令牌

`ADMIN_TOKEN` 用于访问 `/api/v1/admin/**` 和前端 `/admin` 页面：

```env
ADMIN_TOKEN=replace-with-an-independent-random-token
```

管理端登录框只要求该令牌，不需要 GitHub账号或数据库密码。令牌保存在当前页面内存，刷新页面后需要重新输入，不写入 `localStorage`。

不要把 `ADMIN_TOKEN` 设置成 GitHub PAT，也不要用数据库密码充当管理令牌。

## Token 加密密钥

OpenRadar 支持在管理端写入 GitHub Token。该配置在后端使用 `RADAR_ENCRYPTION_KEY` 派生的密钥执行 AES-GCM 加密，接口只返回掩码。

```env
RADAR_ENCRYPTION_KEY=replace-with-a-separate-32-byte-random-key
```

- 环境变量 `GITHUB_TOKEN` 优先于数据库保存的 Token；
- 仅使用环境变量时，可以不把 GitHub Token 写入数据库；
- 缺少加密密钥时，接口会拒绝保存数据库 Token；
- 备份数据库时必须单独保管该密钥；
- 密钥丢失后不能恢复旧密文，应轮换 GitHub Token 并重新保存。

## 每日简报 Webhook

### 获取 Webhook URL

`DAILY_DIGEST_WEBHOOK_URL` 由接收端提供：

- 自建服务：提供可接收 `POST application/json` 的 HTTPS 地址；
- 企业协作平台：在其机器人或自动化设置中创建 Incoming Webhook；
- 云函数或自动化平台：创建 HTTP 触发器，并限制方法、来源和重放策略。

URL 中如果包含 `key`、`token` 或签名参数，应把完整 URL 当作密钥，只保存在 `.env` 或 Secret Manager。

OpenRadar 发送通用 JSON：

```json
{
  "event": "openradar.daily_digest",
  "version": "1.0",
  "digestDate": "YYYY-MM-DD",
  "periodDays": 7,
  "title": "近 7 天增长最快的 GitHub 开源项目",
  "itemCount": 10,
  "text": "Markdown 摘要",
  "items": []
}
```

请求头：

```http
Content-Type: application/json
User-Agent: OpenRadar/1.0 DailyDigest
X-OpenRadar-Event: daily_digest
X-OpenRadar-Signature: sha256=<hex>
```

`items` 包含 `rank`、`fullName`、`description`、`htmlUrl`、`openRadarUrl`、`language`、`stars`、`growth7d` 与 `topics`。接收端若不接受额外字段，需要在中间适配服务中转换格式。

### 验证签名

接收端使用共享 Secret 对**原始请求体字节**计算 HMAC-SHA256，再与请求头中的十六进制值做常量时间比较。

```env
DAILY_DIGEST_WEBHOOK_SECRET=replace-with-a-shared-random-secret
```

未配置 Secret 时不发送签名头。签名用于确认请求来自持有该 Secret 的发送方以及请求体未被修改，不提供加密功能；接收端应只暴露 HTTPS。

### 幂等与重试

- 同一日期已 `DELIVERED` 时，定时任务跳过重复发送；
- Webhook 失败时记录 `FAILED`，管理员可重试；
- 管理员强制重新生成会再次发送该日简报，不应与自动任务同时配置额外重发器；
- 接收端仍建议以 `digestDate + event` 做幂等键，避免网络重试产生重复消息。

## `.env` 与部署平台

### 本地开发

```powershell
Copy-Item .env.example .env
.\scripts\start-backend.ps1
```

脚本只把 `.env` 加载到当前启动进程，不修改系统级环境变量。`.gitignore` 已忽略 `.env` 与 `.env.*`，但保留 `.env.example`。

### Docker Compose

Compose 自动读取项目根目录 `.env`。生产或共享服务器应使用部署平台的 Secret 功能，而不是把 `.env` 放在可公开访问目录。

### Kubernetes / 云平台

把变量配置为后端容器环境变量，来源设置为 Secret。前端容器不需要数据库、Redis、GitHub 或管理端密钥。

不要把 Token 加进 `VITE_*` 环境变量。任何 Vite 变量都会进入浏览器构建产物，不能用于服务端密钥。

## 泄露检查与处置

提交前检查：

```powershell
git status --short
git grep -nE "(github_pat_|BEGIN .*PRIVATE KEY|DAILY_DIGEST_WEBHOOK_SECRET=.+)"
```

注意：不要为了检查而把真实密钥写进命令历史。搜索命中应只包含变量名、空值或占位符。

如果真实密钥已经提交、出现在日志或截图中：

1. 立即在 GitHub、数据库、Redis 或 Webhook 平台**吊销并轮换**；
2. 检查仓库所有分支、Tag、Actions 日志和发布产物；
3. 使用维护者确认过的工具清理 Git 历史，并强制更新所有协作者；
4. 检查泄露期间 API、数据库和消息平台的访问记录；
5. 轮换后更新本地 `.env` 和部署平台 Secret，重启后端；
6. 仅删除当前文件不能消除 Git 历史中的副本。

