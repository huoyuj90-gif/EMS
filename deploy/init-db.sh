#!/usr/bin/env bash
# =====================================================================
# EMS 一键初始化数据库（Linux / MySQL 8）
#   1) 创建库 ems 与应用账号 ems
#   2) 导入 docs/design/schema.sql（建表 + 基础数据）
#   3) 校验表数量
# 用法：
#   sudo DB_ROOT_PASSWORD=xxx APP_DB_PASSWORD=yyy bash deploy/init-db.sh
#   （在仓库根目录执行；非交互，可重复执行：schema.sql 为 DROP + CREATE，会清空业务数据！）
# =====================================================================
set -euo pipefail

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-ems}"
APP_DB_USER="${APP_DB_USER:-ems}"
DB_ROOT_USER="${DB_ROOT_USER:-root}"
DB_ROOT_PASSWORD="${DB_ROOT_PASSWORD:?请通过环境变量 DB_ROOT_PASSWORD 提供 MySQL root 密码}"
APP_DB_PASSWORD="${APP_DB_PASSWORD:?请通过环境变量 APP_DB_PASSWORD 提供应用账号密码}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCHEMA_FILE="${SCHEMA_FILE:-${SCRIPT_DIR}/../docs/design/schema.sql}"

if [[ ! -f "${SCHEMA_FILE}" ]]; then
  echo "[init-db] 找不到建表脚本：${SCHEMA_FILE}" >&2
  exit 1
fi

echo "[init-db] 目标：${DB_HOST}:${DB_PORT}/${DB_NAME}，建表脚本：${SCHEMA_FILE}"

mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_ROOT_USER}" -p"${DB_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS \`${DB_NAME}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE USER IF NOT EXISTS '${APP_DB_USER}'@'localhost' IDENTIFIED BY '${APP_DB_PASSWORD}';
CREATE USER IF NOT EXISTS '${APP_DB_USER}'@'127.0.0.1' IDENTIFIED BY '${APP_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${DB_NAME}\`.* TO '${APP_DB_USER}'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${DB_NAME}\`.* TO '${APP_DB_USER}'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL

echo "[init-db] 导入表结构与基础数据 ..."
mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_ROOT_USER}" -p"${DB_ROOT_PASSWORD}" "${DB_NAME}" < "${SCHEMA_FILE}"

TABLE_COUNT="$(mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_ROOT_USER}" -p"${DB_ROOT_PASSWORD}" -N -B \
  -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${DB_NAME}'")"

echo "[init-db] 完成：${DB_NAME} 共 ${TABLE_COUNT} 张表"
echo "[init-db] 提示：生产环境不要使用演示账号；如需初始化管理员，请见 docs/部署文档.md 第 5 步"
