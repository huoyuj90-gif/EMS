#!/usr/bin/env bash
# =====================================================================
# EMS 一键安装/升级（Linux）
#   前提：已构建好 ems-application/target/ems-application.jar 与 ems-web/dist/
#   做四件事：建目录 → 拷贝产物 → 装 Nginx/systemd 配置 → 重启服务
# 用法（在仓库根目录）：
#   sudo bash deploy/deploy.sh
#   sudo bash deploy/deploy.sh --no-restart     # 只铺文件，不重启
# =====================================================================
set -euo pipefail

APP_DIR="/opt/ems/app"
WEB_DIR="/opt/ems/web"
DOC_DIR="/opt/ems/docs"
UPLOAD_DIR="/data/ems/uploads"
ENV_DIR="/etc/ems"
SERVICE_FILE="/etc/systemd/system/ems.service"
NGINX_FILE="/etc/nginx/conf.d/ems.conf"
RESTART=1

for arg in "$@"; do
  [[ "${arg}" == "--no-restart" ]] && RESTART=0
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
JAR="${REPO_DIR}/ems-application/target/ems-application.jar"
DIST="${REPO_DIR}/ems-web/dist"

[[ -f "${JAR}" ]] || { echo "[deploy] 缺少 ${JAR}，请先执行 mvn -DskipTests package" >&2; exit 1; }
[[ -d "${DIST}" ]] || { echo "[deploy] 缺少 ${DIST}，请先在 ems-web 执行 npm run build" >&2; exit 1; }

echo "[deploy] 1/4 创建目录与运行账号"
id -u ems >/dev/null 2>&1 || useradd --system --home "${APP_DIR}" --shell /usr/sbin/nologin ems
mkdir -p "${APP_DIR}" "${WEB_DIR}" "${DOC_DIR}" "${UPLOAD_DIR}" "${ENV_DIR}"
chown -R ems:ems "${APP_DIR}" "${UPLOAD_DIR}"
chmod 750 "${UPLOAD_DIR}"

echo "[deploy] 2/4 拷贝产物"
install -m 640 -o ems -g ems "${JAR}" "${APP_DIR}/ems-application.jar"
rm -rf "${WEB_DIR:?}"/*
cp -r "${DIST}/." "${WEB_DIR}/"
chown -R root:root "${WEB_DIR}"
cp -f "${REPO_DIR}/docs/部署文档.md" "${DOC_DIR}/" 2>/dev/null || true

echo "[deploy] 3/4 安装配置"
if [[ ! -f "${ENV_DIR}/ems.env" ]]; then
  install -m 640 -o root -g ems "${SCRIPT_DIR}/ems.env.example" "${ENV_DIR}/ems.env"
  echo "[deploy] 已生成 ${ENV_DIR}/ems.env，请先修改数据库密码与 JWT 密钥再启动！"
fi
install -m 644 "${SCRIPT_DIR}/ems.service" "${SERVICE_FILE}"
install -m 644 "${SCRIPT_DIR}/nginx-ems.conf" "${NGINX_FILE}"
systemctl daemon-reload

echo "[deploy] 4/4 校验并(重)启动"
nginx -t
if [[ "${RESTART}" -eq 1 ]]; then
  systemctl enable ems >/dev/null
  systemctl restart ems
  systemctl reload nginx
  sleep 3
  systemctl --no-pager --lines=0 status ems || true
  curl -fsS -o /dev/null -w "[deploy] 后端健康检查 HTTP %{http_code}\n" http://127.0.0.1:8080/api/meta/enums || \
    echo "[deploy] 健康检查失败：journalctl -u ems -n 80 --no-pager" >&2
else
  echo "[deploy] 已跳过重启（--no-restart）"
fi

echo "[deploy] 完成。上传目录：${UPLOAD_DIR}；日志：journalctl -u ems -f"
