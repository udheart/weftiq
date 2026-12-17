# 织脉 · Weftiq

> 编织全渠道对话，让人机协同如脉搏般自然  
> Weave every channel. Sync human and AI in real time.

**Weftiq（织脉）** 是一款面向 Open-Core 模式的高并发全渠道即时通讯与 AI-人工协同客服引擎。本仓库为 **Weftiq Community Edition（社区版）**，提供完整核心引擎与标准化扩展契约，便于社区二次开发以及企业版（`weftiq-ee`）无侵入扩展。

## 技术栈

- **后端**：Java 17 · Spring Boot 3.x · Maven 多模块（`weftiq-spi` / `weftiq-core` / `weftiq-server`）· SpringDoc OpenAPI 3
- **前端工作台**：React 19 · TypeScript · Vite (SPA) · Tailwind CSS v4 · shadcn/ui 体系 · Zustand · TanStack Query · React Router · i18next
- **访客端组件**：Preact · Vite Library Mode · Shadow DOM 隔离

## 项目结构

```text
weftiq/
├── backend/                   # Java 17 + Spring Boot 3.x 多模块后端
│   ├── pom.xml
│   ├── weftiq-spi/            # 扩展契约接口层（CE/EE 公共边界）
│   ├── weftiq-core/           # 社区版核心领域与默认实现
│   └── weftiq-server/         # 社区版启动入口与 API 层
└── frontend/                  # pnpm Workspace 前端多包工程
    ├── packages/plugin-api/   # 前端插件与插槽注册契约（CE/EE 公共边界）
    └── apps/
        ├── console/           # 坐席工作台 & 管理后台 (React 19 + Vite)
        └── widget/            # 访客端嵌入浮窗组件 (Preact + Shadow DOM)
```

## 快速开始

### 1. 启动后端（Java 17 + Maven 3.9+）
```bash
cd backend
mvn test
mvn -pl weftiq-server -am spring-boot:run
```
启动后可访问：
- 系统元信息与已加载扩展：`http://localhost:8080/api/v1/system/info`
- 健康检查：`http://localhost:8080/actuator/health`
- OpenAPI 文档：`http://localhost:8080/swagger-ui.html`

### 2. 启动前端（Node.js 20+ + pnpm）
```bash
cd frontend
pnpm install
pnpm dev:console   # 坐席工作台（默认 http://localhost:5173，自动代理 /api 至 8080）
pnpm dev:widget    # 访客端嵌入组件预览（默认 http://localhost:5174）
```

## CE / EE 双仓库扩展机制

- **后端扩展**：私有库 `weftiq-ee` 引入 `weftiq-spi` 与 `weftiq-core` 作为 Maven 依赖，通过实现 `WeftiqExtension`、`ChannelAdapter`、`AiCopilotProvider` 或覆盖 `@ConditionalOnMissingBean` Bean 装配企业级模块，无需修改社区版源码。
- **前端扩展**：私有库 `weftiq-ee` 引入 `@weftiq/plugin-api` 与坐席台外壳，通过 `registerPlugin(...)` 注册企业版路由、导航菜单与坐席侧边栏面板。

## 开源协议

Weftiq Community Edition（本仓库）采用 [Apache License 2.0](./LICENSE) 开源协议。

