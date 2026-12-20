#!/usr/bin/env bash
# 织脉 · Weftiq 单 Jar 一体化交付打包脚本（Linux / macOS）
# 产出：dist-standalone/weftiq-server.jar（已内嵌坐席工作台 SPA 与访客浮窗）+ dist-standalone/application.yml

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "[1/3] 构建坐席工作台与访客浮窗前端产物..."
(cd "$ROOT_DIR/frontend" && pnpm build)

echo "[2/3] 使用 Maven standalone profile 打入前端静态资源并生成可执行 Jar..."
(cd "$ROOT_DIR/backend" && mvn -B package -Pstandalone -DskipTests)

echo "[3/3] 整理交付产物至 dist-standalone/ ..."
OUT_DIR="$ROOT_DIR/dist-standalone"
mkdir -p "$OUT_DIR"

JAR_FILE=$(find "$ROOT_DIR/backend/weftiq-server/target" -maxdepth 1 -name 'weftiq-server-*.jar' ! -name '*.original' | head -n 1)
if [[ -z "$JAR_FILE" ]]; then
  echo "未找到生成的 weftiq-server Jar 文件" >&2
  exit 1
fi

cp "$JAR_FILE" "$OUT_DIR/weftiq-server.jar"
sed -e 's#jdbc:mysql://mysql:3306#jdbc:mysql://127.0.0.1:3306#g' -e 's#/app/data/uploads#./data/uploads#g' "$ROOT_DIR/deploy/application-prod.yml" > "$OUT_DIR/application.yml"

echo "打包完成！交付目录：$OUT_DIR"
echo "  - weftiq-server.jar（含后端 API/WS + 工作台 SPA + /weftiq-widget.iife.js）"
echo "  - application.yml（物理机配置文件，密钥通过环境变量注入）"
