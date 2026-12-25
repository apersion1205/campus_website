# campus_website

河北工程大学计算机协会官网 —— 面向本校学生的校园服务聚合门户与学习交流平台。

## 项目状态

需求规格已定稿（v1.0），进入开发准备阶段。当前仅包含文档，代码脚手架待初始化。

## 文档

| 文档 | 说明 |
|---|---|
| [需求规格说明书](docs/需求规格说明书.md) | 功能需求、非功能需求、数据设计、接口约定、权限矩阵、验收标准与待确认事项 |
| [迭代计划](docs/迭代计划.md) | 里程碑、分阶段任务、并行事项与风险提示 |

原始参考材料：`ds：.docx`、`一些细节 (1).docx`、`网站开发.docx`。

## 技术栈

- **前端**：Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus
- **后端**：JDK 17+、Spring Boot 3、Spring Security 6、MyBatis-Plus、MySQL 8、Redis 7、MinIO、JWT、WebSocket（STOMP）
- **部署**：Docker Compose、Nginx、GitHub Actions

## 目录规划

```
campus_website/
├── frontend/      # Vue 3 + TS 前端（用户端 + /admin 管理端）
├── backend/       # Spring Boot 后端
├── deploy/        # docker-compose、nginx 配置、数据库初始化脚本
├── docs/          # 需求、设计、接口、部署、压测与面试材料
└── .github/       # CI 工作流
```

## 里程碑

| 里程碑 | 时间 | 内容 |
|---|---|---|
| M0 | 2026-12-28 ~ 2027-01-10 | 立项、骨架与预研 |
| M1 | 2027-01-11 ~ 01-24 | 认证与权限 |
| M2 | 2027-01-25 ~ 02-21 | 主页与日历 |
| M3 | 2027-02-22 ~ 03-28 | 课程资料库与内容安全 |
| M4 | 2027-03-29 ~ 04-11 | 站内信与树洞 |
| M5 | 2027-04-12 ~ 04-25 | 教务对接、测试与上线 |
| M6 | 2027-04-26 ~ 04-30 | 收尾与面试准备 |
