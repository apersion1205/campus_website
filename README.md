# campus_website

河北工程大学计算机协会官网 —— 面向本校学生的校园服务聚合门户与学习交流平台。

## 项目状态

**M4 站内信与树洞已完成**（2026-12-26）：M0–M4 均已交付（认证与 RBAC、主页与三模式日历、课程资料库与内容安全、通知公告爬取、站内信私信/附件/STOMP WebSocket 推送/公告群发、树洞匿名社区与后台审核禁言）。真实学校统一身份认证仍待 8:00–20:00 抓包后接入（当前开发环境使用模拟登录）。下一步：M5 教务真实对接、测试、压测与上线部署。

## 文档

| 文档 | 说明 |
|---|---|
| [需求规格说明书](docs/需求规格说明书.md) | 功能需求、非功能需求、数据设计、接口约定、权限矩阵、验收标准与待确认事项 |
| [迭代计划](docs/迭代计划.md) | 里程碑、分阶段任务、并行事项与风险提示 |

原始参考材料：`ds：.docx`、`一些细节 (1).docx`、`网站开发.docx`。

## 技术栈

- **前端**：Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus + Axios + `@stomp/stompjs`（`frontend/`）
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
└── docs/                      # 需求、迭代计划、导出文档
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
mvn spring-boot:run
# 或打包后运行：mvn -DskipTests package && java -jar target/campus-website-backend-0.1.0-SNAPSHOT.jar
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
cd backend && mvn test                 # JUnit 5 单元测试
cd frontend && npm run test            # Vitest 单元测试
cd frontend && npm run build           # 类型检查 + 生产构建
```

## 里程碑

| 里程碑 | 时间 | 内容 | 状态 |
|---|---|---|---|
| M0 | 2026-12-28 ~ 2027-01-10 | 立项、骨架与预研 | 已完成（2026-12-26 提前） |
| M1 | 2027-01-11 ~ 01-24 | 认证与权限 | 已完成（模拟 SSO，真实 SSO 待抓包） |
| M2 | 2027-01-25 ~ 02-21 | 主页与日历 | 已完成 |
| M3 | 2027-02-22 ~ 03-28 | 课程资料库与内容安全 | 已完成 |
| M4 | 2027-03-29 ~ 04-11 | 站内信与树洞 | 已完成（2026-12-26 提前） |
| M5 | 2027-04-12 ~ 04-25 | 教务对接、测试与上线 | 未开始 |
| M6 | 2027-04-26 ~ 04-30 | 收尾与面试准备 | 未开始 |
