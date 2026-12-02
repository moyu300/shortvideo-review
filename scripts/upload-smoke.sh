#!/usr/bin/env bash
# 分片上传冒烟脚本：登录 -> init -> 分片 -> complete -> 轮询审核状态
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
APP_USERNAME="${APP_USERNAME:-smoke}"
APP_PASSWORD="${APP_PASSWORD:-123456}"
CATEGORY_ID="${CATEGORY_ID:-100}"
FILE_NAME="${FILE_NAME:-smoke-upload.mp4}"
TITLE="${TITLE:-smoke-upload}"
SIZE="${SIZE:-1048576}"

PYTHON="${PYTHON:-}"
if [ -z "$PYTHON" ]; then
  if command -v python3 >/dev/null 2>&1; then PYTHON=python3; else PYTHON=python; fi
fi

json_get() {
  "$PYTHON" -c "import sys,json;print(json.load(sys.stdin)$1)"
}

LOGIN=$(curl -s -X POST "$BASE_URL/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"$APP_USERNAME\",\"password\":\"$APP_PASSWORD\"}")
echo "login: $LOGIN"
if ! echo "$LOGIN" | grep -q '"code":200'; then
  echo "登录失败，请确认用户和密码" >&2
  exit 1
fi
TOKEN=$(echo "$LOGIN" | json_get "['data']['accessToken']")
AUTH="Authorization: Bearer $TOKEN"

INIT=$(curl -s -X POST "$BASE_URL/admin/video/upload/init" \
  -H "$AUTH" -H "Content-Type: application/json" \
  -d "{\"fileName\":\"$FILE_NAME\",\"title\":\"$TITLE\",\"sizeBytes\":$SIZE,\"contentType\":\"video/mp4\",\"categoryId\":$CATEGORY_ID}")
echo "init: $INIT"
if ! echo "$INIT" | grep -q '"code":200'; then
  echo "初始化上传失败" >&2
  exit 1
fi
VIDEO_ID=$(echo "$INIT" | json_get "['data']['videoId']")
UPLOAD_ID=$(echo "$INIT" | json_get "['data']['uploadId']")
CHUNK_SIZE=$(echo "$INIT" | json_get "['data']['chunkSize']")
TOTAL_PARTS=$(echo "$INIT" | json_get "['data']['totalParts']")
echo "videoId=$VIDEO_ID uploadId=$UPLOAD_ID chunkSize=$CHUNK_SIZE totalParts=$TOTAL_PARTS"

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT
head -c "$SIZE" /dev/zero > "$TMP_DIR/source.bin"
split -b "$CHUNK_SIZE" "$TMP_DIR/source.bin" "$TMP_DIR/part-"

PART_NUMBER=1
for PART_FILE in "$TMP_DIR"/part-*; do
  UPLOAD_FILE="$PART_FILE"
  if command -v cygpath >/dev/null 2>&1; then
    UPLOAD_FILE=$(cygpath -m "$PART_FILE")
  fi
  RESP=$(curl -sS -X PUT \
    "$BASE_URL/admin/video/upload/$UPLOAD_ID/part?partNumber=$PART_NUMBER" \
    -H "$AUTH" \
    -F "file=@$UPLOAD_FILE;type=application/octet-stream")
  echo "part $PART_NUMBER -> $RESP"
  PART_NUMBER=$((PART_NUMBER + 1))
done

COMPLETE=$(curl -s -X POST "$BASE_URL/admin/video/upload/$UPLOAD_ID/complete" -H "$AUTH")
echo "complete: $COMPLETE"

for i in $(seq 1 30); do
  VIDEO=$(curl -s "$BASE_URL/admin/video/$VIDEO_ID" -H "$AUTH")
  STATUS=$(echo "$VIDEO" | json_get "['data']['status']")
  echo "poll $i: $STATUS"
  case "$STATUS" in
    PUBLISHED|REJECTED|FAILED) break ;;
  esac
  sleep 1
done

echo "tasks: $(curl -s "$BASE_URL/admin/review/tasks/$VIDEO_ID" -H "$AUTH")"
echo "records: $(curl -s "$BASE_URL/admin/review/records/$VIDEO_ID" -H "$AUTH")"
