# 织脉 · Weftiq

**Weftiq（织脉）** 是一款面向单租户私有化独立部署、采用 Open-Core 模式的高并发全渠道即时通讯与 AI-人工协同客服系统。本仓库为 **Weftiq Community Edition（社区开源版）**，提供完整可交付的客服核心引擎、网站客服浮窗、AI 副驾驶与标准化扩展契约（SPI / 前端插件插槽）。

## 核心能力（Community Edition）

- **全渠道统一入出站引擎**：标准化 `InboundMessage` / `OutboundMessage` 流水线，内置幂等防重、访客解析、会话序号递增、48h 回复窗口校验与最小负载坐席分配。
- **网站客服浮窗（`@weftiq/widget`）**：Preact + Shadow DOM 样式隔离（gzip 约 10 kB），支持断线增量补拉、动态拉取渠道欢迎语、图片/文件上传，一行 `<script>` 即可嵌入任意官网。
- **实时坐席工作台（`@weftiq/console`）**：今日运营概览看板、三栏收件箱、双向 WebSocket 实时收发、已读回执与正在输入提示、失败消息一键重试、图片/文件富媒体与截图粘贴、访客档案编辑与历史会话回溯、快捷回复（`/` 触发）、会话标签、新消息提示音与后台桌面通知、渠道与坐席管理、中英双语切换。
- **开放自定义 Webhook 渠道**：标准化入站接收接口与出站回调适配器，支持 `X-Weftiq-Signature`（HMAC-SHA256）双向验签，便于开发者接入自有 App、H5 或业务系统。
- **认证与权限体系**：空库首次访问 `/setup` 一次性初始化超级管理员、无状态 HS256 JWT 认证、管理员/坐席角色隔离、停用账号令牌即时失效、坐席改密与管理员重置密码。
- **AI 协同与坐席 Copilot**：兼容 OpenAI 协议（DeepSeek / 通义千问 / OpenAI / Ollama 等），支持坐席侧边栏 SSE 逐字流式推荐回复与采纳统计、渠道 `auto_reply` 自动接待及关键词/异常兜底转人工。

## 技术栈

- **后端**：Java 17 · Spring Boot 3.4 · Maven 多模块（`weftiq-spi` / `weftiq-core` / `weftiq-web` / `weftiq-server`）· MyBatis-Plus · MySQL 8.0 · Flyway · SpringDoc OpenAPI 3
- **前端工作台**：React 19 · TypeScript · Vite (SPA) · Tailwind CSS v4 · Zustand · TanStack Query · React Router · i18next
- **访客端组件**：Preact · Vite Library Mode · Shadow DOM 隔离

## 项目结构

```text
weftiq/
├── backend/                   # Java 17 + Spring Boot 3.x 多模块后端
│   ├── pom.xml
│   ├── weftiq-spi/            # 扩展契约接口层（CE/EE 公共边界）
│   ├── weftiq-core/           # 社区版核心领域、持久层与默认实现
│   ├── weftiq-web/            # 可复用 REST API、鉴权拦截与 WebSocket 网关层
│   └── weftiq-server/         # 社区版启动入口与单 Jar 交付打包壳
├── frontend/                  # pnpm Workspace 前端多包工程
│   ├── packages/plugin-api/   # 前端插件与插槽注册契约（CE/EE 公共边界）
│   └── apps/
│       ├── console/           # 坐席工作台 & 管理后台 (React 19 + Vite)
│       └── widget/            # 访客端嵌入浮窗组件 (Preact + Shadow DOM)
├── deploy/                    # 私有化交付配置（Dockerfile / Nginx / systemd / 单 Jar 打包脚本）
├── docker-compose.yml         # Docker Compose 一键部署编排
└── .env.example               # 敏感密钥环境变量模板
```

---

## 私有化部署指南（三种交付形态）

系统严格遵循「**敏感密钥走环境变量，普通业务配置走 YAML 文件**」的安全规范。首次启动并访问工作台时，若数据库为空将自动进入 `/setup` 引导创建首位超级管理员。

### 方式一：Docker Compose 一键部署（推荐容器环境）

1. 复制环境变量模板并填写真实密钥（`WEFTIQ_DB_PASSWORD`、`WEFTIQ_JWT_SECRET` 以及可选的 AI 密钥）：
   ```bash
   cp .env.example .env
   ```
2. 按需编辑 [deploy/application-prod.yml](./deploy/application-prod.yml) 中的普通业务参数（如开启 `weftiq.ai.enabled: true`、修改模型地址与聊天模型名称）。
3. 一键启动（包含 MySQL 8.0 + 后端服务 + Nginx 单端口入口）：
   ```bash
   docker compose up -d --build
   ```
4. 浏览器访问 `http://服务器IP:8088` 完成管理员初始化；外部网站直接引入 `http://服务器IP:8088/weftiq-widget.iife.js` 即可挂载客服浮窗。

### 方式二：单 Jar 一体化部署（免 Docker / 免 Nginx，仅需 JDK 17 + MySQL 8.0）

适合政企内网、离线机房或中小客户极简单机交付：

1. 在构建机执行一体化打包脚本（将前端工作台 SPA 与访客浮窗打入 Jar 内）：
   ```bash
   # Linux / macOS
   ./deploy/build-standalone.sh

   # Windows PowerShell
   .\deploy\build-standalone.ps1
   ```
2. 将生成的 `dist-standalone/weftiq-server.jar` 与 `dist-standalone/application.yml` 上传至目标服务器（例如 `/opt/weftiq/`）。
3. 配置环境变量并启动（生产环境建议配合 [deploy/weftiq.service](./deploy/weftiq.service) 托管为 `systemd` 服务）：
   ```bash
   export WEFTIQ_DB_PASSWORD="your-db-password"
   export WEFTIQ_JWT_SECRET="your-32-plus-char-jwt-secret"
   export WEFTIQ_AI_API_KEY=""
   export WEFTIQ_AI_EMBEDDING_API_KEY=""

   java -jar /opt/weftiq/weftiq-server.jar --spring.config.additional-location=file:/opt/weftiq/application.yml
   ```
4. 浏览器直接访问 `http://服务器IP:8080` 即可使用坐席工作台，访客浮窗脚本地址为 `http://服务器IP:8080/weftiq-widget.iife.js`。

### 方式三：物理机独立 Jar + 客户自带 Nginx（适合已有 HTTPS/负载均衡体系）

1. 后端常规打包 `cd backend && mvn package -DskipTests`，配合 [deploy/weftiq.service](./deploy/weftiq.service) 启动于 `127.0.0.1:8080`。
2. 前端构建 `cd frontend && pnpm build`，将 `apps/console/dist/*` 与 `apps/widget/dist/weftiq-widget.iife.js` 拷贝至 Nginx 静态目录。
3. 参考 [deploy/nginx.conf](./deploy/nginx.conf) 配置站点（将其中的 `backend:8080` 替换为 `127.0.0.1:8080`，已内置 SPA 路由回退、WebSocket 代理与 Copilot SSE 零缓冲配置）。

---

## 本地开发快速开始

### 1. 启动后端（JDK 17 + Maven 3.9+ + MySQL 8.0）

先在 `backend/weftiq-server/src/main/resources/` 下创建本地配置 `application-local.yml`（已被 `.gitignore` 忽略）配置数据库连接，再执行：

```bash
cd backend
mvn install -DskipTests
mvn -pl weftiq-server spring-boot:run -Dspring-boot.run.profiles=local
```

常用调试地址：
- 系统元信息与已加载扩展：`http://127.0.0.1:8080/api/v1/system/info`
- 健康检查：`http://127.0.0.1:8080/actuator/health`
- OpenAPI 文档：`http://127.0.0.1:8080/swagger-ui.html`

### 2. 启动前端（Node.js 20+ + pnpm 10+）

```bash
cd frontend
pnpm install
pnpm dev:console   # 坐席工作台（http://127.0.0.1:5173，自动代理 /api 与 /ws 至 8080）
pnpm dev:widget    # 访客浮窗测试页（http://127.0.0.1:5174）
```

## 开放 Webhook 渠道接入示例

在工作台「渠道接入」新建 `webhook` 类型渠道（配置出站 `callbackUrl` 与可选签名密钥 `webhookSecret`）后：

- **外部系统推送消息入站**：`POST /api/v1/webhooks/{channelKey}/inbound`
  - 若配置了 `webhookSecret`，请求头需携带 `X-Weftiq-Signature: sha256=<HMAC_SHA256_HEX(secret, rawBody)>`。
  ```json
  {
    "externalUserId": "user-10086",
    "externalMsgId": "ext-msg-001",
    "msgType": "text",
    "content": "您好，想咨询一下发货进度",
    "visitor": { "displayName": "王先生" }
  }
  ```
- **坐席/AI 回复出站回调**：系统将自动以 `POST` 方式推送标准化 JSON（附带 `X-Weftiq-Signature`）至渠道配置的 `callbackUrl`，支持 `text / image / file` 消息类型。

## CE / EE 双仓库扩展机制

- **后端扩展**：私有库引入 `weftiq-spi`、`weftiq-core` 与 `weftiq-web` 作为 Maven 依赖，通过实现 `WeftiqExtension`、`ChannelAdapter`、`AiCopilotProvider`、`AuthTokenService`、`PublicEndpointProvider`、`MediaStorageProvider` 或覆盖 `@ConditionalOnMissingBean` Bean 装配企业级能力，无需修改社区版源码。
- **前端扩展**：私有库引入 `@weftiq/plugin-api` 与坐席工作台外壳，通过 `registerPlugin` / `WeftiqConsoleApp` 注册扩展路由、导航菜单、坐席侧边栏面板与扩展渠道类型表单（`channelTypes`）。

## 开源协议

Weftiq Community Edition（本仓库）采用 [Apache License 2.0](./LICENSE) 开源协议。
