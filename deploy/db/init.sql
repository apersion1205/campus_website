-- MySQL 容器首次初始化时执行；业务表结构由后端 Flyway 迁移脚本管理（backend/src/main/resources/db/migration）
CREATE DATABASE IF NOT EXISTS campus_website
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
