#!/usr/bin/env bash
# 生产恢复脚本：从 backup.sh 产物恢复 MySQL 与 MinIO。
# 用法：./restore.sh <mysql-YYYYmmdd-HHMMSS.sql.gz> [minio-YYYYmmdd-HHMMSS.tar.gz]
# 注意：恢复会覆盖现有数据，执行前请先停止 backend 容器。
set -euo pipefail

if [ $# -lt 1 ]; then
  echo "用法: $0 <mysql-备份文件.sql.gz> [minio-备份文件.tar.gz]" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ENV_FILE:-$SCRIPT_DIR/.env.prod}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

MYSQL_CONTAINER="${MYSQL_CONTAINER:-campus-mysql}"
MINIO_CONTAINER="${MINIO_CONTAINER:-campus-minio}"
MYSQL_FILE="$1"
MINIO_FILE="${2:-}"

if [ -z "${MYSQL_ROOT_PASSWORD:-}" ]; then
  echo "[restore] 缺少 MYSQL_ROOT_PASSWORD（请配置 deploy/.env.prod 或环境变量）" >&2
  exit 1
fi
if [ ! -f "$MYSQL_FILE" ]; then
  echo "[restore] 找不到 MySQL 备份文件：$MYSQL_FILE" >&2
  exit 1
fi

echo "[restore] 请确认已停止 backend：docker stop campus-backend"
echo "[restore] 恢复 MySQL：$MYSQL_FILE"
gzip -dc "$MYSQL_FILE" | docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" \
  mysql -uroot --default-character-set=utf8mb4

if [ -n "$MINIO_FILE" ]; then
  if [ ! -f "$MINIO_FILE" ]; then
    echo "[restore] 找不到 MinIO 备份文件：$MINIO_FILE" >&2
    exit 1
  fi
  MINIO_DIR="$(cd "$(dirname "$MINIO_FILE")" && pwd)"
  MINIO_NAME="$(basename "$MINIO_FILE")"
  echo "[restore] 恢复 MinIO 数据卷：$MINIO_FILE"
  docker run --rm --volumes-from "$MINIO_CONTAINER" -v "$MINIO_DIR:/backup:ro" alpine:3.20 \
    sh -c "rm -rf /data/* && tar xzf /backup/$MINIO_NAME -C /data"
fi

echo "[restore] 完成。请启动 backend 并检查 /actuator/health 与业务页面。"
