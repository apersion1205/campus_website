# campus_website

河北工程大学计算机协会官网 —— 面向本校学生的校园服务聚合门户与学习交流平台。

## 项目状态

**M5 教务对接、测试与压测 + M6 文档已完成**（2026-12-26）：M0–M6 研发工作基本完成——认证与 RBAC、主页与三模式日历、课程资料库与内容安全（含开源资料定时抓取、正版软件/付费资源官方入口）、通知公告爬取、站内信（STOMP WebSocket 实时推送）与公告群发、树洞社区、教务查询（正方 V9 真实对接，成绩/课表/考试、导入课表与事务日历、每日自动更新）、管理后台（仪表盘 / 用户管理 / 操作日志 / 审核与发布）、反馈与举报页、250 项后端单元测试、JMeter 压测（200 并发 845 QPS / 0 错误）、生产 Docker/Nginx/备份脚本与全部交付文档。待完成事项：真实学校统一身份认证参数核实（标准 CAS 协议实现与 `/api/v1/auth/sso/login|callback` 已就绪，融合门户/CAS 仅限校园网访问，需校园网或 VPN 联调）、云服务器购买/域名 ICP 备案/真实证书上线、GitHub Actions 工作流（需 gh workflow scope）。

## 文档

| 文档 | 说明 |
|---|---|
| [需求规格说明书](docs/需求规格说明书.md) | 功能需求、非功能需求、数据设计、接口约定、权限矩阵、验收标准与待确认事项 |
| [迭代计划](docs/迭代计划.md) | 里程碑、分阶段任务、并行事项与风险提示 |
| [开发进度](docs/开发进度.md) | 里程碑完成记录、待办与本地运行提示 |
| [接口文档（OpenAPI）](docs/api/openapi.json) | 导出的 OpenAPI 3.1 文档（132 个接口；开发环境 `/swagger-ui.html` 可交互查看） |
| [数据库设计说明](docs/数据库设计说明.md) | 表结构、索引、状态机与迁移版本（V1–V11） |
| [部署运维手册](docs/部署运维手册.md) | 生产 Docker Compose、Nginx HTTPS、备份恢复与故障处理 |
| [压测报告](docs/压测报告.md) | JMeter 200 并发压测结果、优化前后对比与复现方式（计划：`docs/jmeter/campus-read-load-test.jmx`） |
| [安全自查](docs/安全自查.md) | 认证授权、越权、XSS、上传、限流、敏感数据与响应头自查清单 |
| [面试材料](docs/面试材料.md) | 架构图、核心流程时序、技术亮点、演示路径与可改进点 |
| [首页设计说明](docs/首页设计说明.md) | 首页经典 Element Plus 布局结构、数据来源与交互说明 |

原始参考材料：`ds：.docx`、`一些细节 (1).docx`、`网站开发.docx`。

## 技术栈

- **前端**：Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus + Axios + `@stomp/stompjs`（`frontend/`）
- **测试与压测**：JUnit 5 + Mockito + JaCoCo、Vitest、Apache JMeter 5.6.3
- **后端**：JDK 17+、Spring Boot 3.5、Spring Security 6、MyBatis-Plus 3.5、MySQL 8、Redis 7、MinIO、JWT（jjwt 0.13）、Flyway、SpringDoc OpenAPI（`backend/`）
- **部署**：Docker Compose、Nginx、GitHub Actions

## 目录结构

```
campus_website/
├── frontend/                  # Vue 3 + TS 前端（用户端 + /admin 管理端）
│   ├── src/api/               # Axios 封装与接口模块
│   ├── src/layouts/           # 全局布局（顶栏、移动端抽屉导航）
│   ├── src/router/            # 路由
│   ├── src/stores/            # Pinia 状态
│   ├── src/views/             # 页面
│   └── src/utils/             # 工具函数与单测
├── backend/                   # Spring Boot 后端
│   └── src/main/
│       ├── java/edu/hebeu/campus/
│       │   ├── common/        # 统一响应 Result / 错误码 / 业务异常 / 全局异常处理
│       │   ├── config/        # Security、MyBatis-Plus、Jackson、OpenAPI 配置
│       │   ├── security/      # JWT 签发解析与认证过滤器
│       │   └── module/        # 业务模块（system 起步，其余按里程碑添加）
│       └── resources/
│           ├── application*.yml
│           └── db/migration/  # Flyway 迁移脚本（V1 RBAC 表、V2 内置角色）
├── deploy/
│   ├── docker-compose.dev.yml # 本地开发基础设施（MySQL / Redis / MinIO）
│   ├── .env.example
│   └── db/init.sql
└── docs/                      # 需求、进度、数据库设计、部署运维、压测报告、安全自查、面试材料、OpenAPI、JMeter 计划
```

## 快速开始

### 1. 启动本地基础设施

```bash
cp deploy/.env.example deploy/.env
docker compose -f deploy/docker-compose.dev.yml up -d
```

启动三个容器：MySQL 8（`localhost:3306`，库 `campus_website`，用户 `campus / campus_dev_pw`）、Redis 7（`localhost:6379`）、MinIO（API `localhost:9000`，控制台 `localhost:9001`，`minioadmin / minioadmin123`）。

### 2. 启动后端（JDK 17）

```bash
cd backend
CAMPUS_ADMIN_STUDENT_NO=230210207 mvn spring-boot:run
# 或打包后运行：mvn -DskipTests package && java -jar target/campus-website-backend-0.1.0-SNAPSHOT.jar
# 教务与登录：使用正方 V9 真实教务账号密码登录，登录即完成教务绑定（不提供模拟登录/模拟数据）
```

启动时 Flyway 自动执行 `db/migration` 下的迁移脚本。验证：

- 健康检查：<http://localhost:8080/api/v1/health>
- WebSocket：`ws://localhost:8080/ws`（STOMP，CONNECT 帧携带 `Authorization: Bearer <accessToken>`）
- 接口文档：<http://localhost:8080/swagger-ui.html>
- Actuator：<http://localhost:8080/actuator/health>

### 3. 启动前端

```bash
cd frontend
npm install        # 已配置 npmmirror 源（frontend/.npmrc）
npm run dev        # http://localhost:5173，/api 代理到 localhost:8080
```

### 4. 测试与构建

```bash
cd backend && mvn test                 # JUnit 5 单元测试 + JaCoCo 覆盖率报告 target/site/jacoco/index.html
cd frontend && npm run test            # Vitest 单元测试
cd frontend && npm run build           # 类型检查 + 生产构建
```

## 里程碑

| 里程碑 | 时间 | 内容 | 状态 |
|---|---|---|---|
| M0 | 2026-12-28 ~ 2027-01-10 | 立项、骨架与预研 | 已完成（2026-12-26 提前） |
| M1 | 2027-01-11 ~ 01-24 | 认证与权限 | 已完成（正方教务真实登录；统一身份认证 CAS 已实现，待校园网联调） |
| M2 | 2027-01-25 ~ 02-21 | 主页与日历 | 已完成 |
| M3 | 2027-02-22 ~ 03-28 | 课程资料库与内容安全（含开源资料定时抓取、正版软件/付费资源官方入口） | 已完成 |
| M4 | 2027-03-29 ~ 04-11 | 站内信与树洞 | 已完成（2026-12-26 提前） |
| M5 | 2027-04-12 ~ 04-25 | 教务对接、测试与压测、部署产物 | 基本完成（真实 SSO/正方联调与服务器上线待外部条件） |
| M6 | 2027-04-26 ~ 04-30 | 收尾与面试准备 | 文档基本完成（演示数据/演示脚本随上线补充） |
