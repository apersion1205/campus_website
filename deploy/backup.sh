#!/usr/bin/env bash
# 生产备份脚本：MySQL 逻辑备份 + MinIO 数据卷归档，默认保留最近 7 天。
# 建议 crontab（每天 03:30，并同步到异地存储）：
#   30 3 * * * /opt/campus_website/deploy/backup.sh >> /var/log/campus-backup.log 2>&1
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ENV_FILE:-$SCRIPT_DIR/.env.prod}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

BACKUP_DIR="${BACKUP_DIR:-$SCRIPT_DIR/backups}"
KEEP_DAYS="${KEEP_DAYS:-7}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-campus-mysql}"
MINIO_CONTAINER="${MINIO_CONTAINER:-campus-minio}"
DB_NAME="${MYSQL_DATABASE:-campus_website}"
STAMP="$(date +%Y%m%d-%H%M%S)"

if [ -z "${MYSQL_ROOT_PASSWORD:-}" ]; then
  echo "[backup] 缺少 MYSQL_ROOT_PASSWORD（请配置 deploy/.env.prod 或环境变量）" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"

echo "[backup] $(date '+%F %T') 开始备份 MySQL 数据库 $DB_NAME"
docker exec -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" \
  mysqldump -uroot --single-transaction --routines --triggers --databases "$DB_NAME" \
  | gzip > "$BACKUP_DIR/mysql-$STAMP.sql.gz"

echo "[backup] $(date '+%F %T') 开始备份 MinIO 数据卷"
docker run --rm --volumes-from "$MINIO_CONTAINER" -v "$BACKUP_DIR:/backup" alpine:3.20 \
  tar czf "/backup/minio-$STAMP.tar.gz" -C /data .

echo "[backup] 清理超过 $KEEP_DAYS 天的备份"
find "$BACKUP_DIR" -type f \( -name 'mysql-*.sql.gz' -o -name 'minio-*.tar.gz' \) -mtime +"$KEEP_DAYS" -delete

echo "[backup] 完成：$BACKUP_DIR/mysql-$STAMP.sql.gz 与 $BACKUP_DIR/minio-$STAMP.tar.gz"
