#!/usr/bin/env bash
set -euo pipefail

# 用法: ./scripts/build-p2ptun-core.sh [p2ptun 源码目录]
# 若不传参数，默认克隆 https://github.com/Hana-ame/p2ptun 到临时目录并交叉编译。

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
JNILIBS_DIR="$ROOT_DIR/app/src/main/jniLibs"
SRC_DIR="${1:-}"

if [ -z "$SRC_DIR" ]; then
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' EXIT
  git clone --depth=1 https://github.com/Hana-ame/p2ptun.git "$TMP_DIR/p2ptun"
  SRC_DIR="$TMP_DIR/p2ptun"
fi

echo "==> Building p2ptun binaries from $SRC_DIR"
mkdir -p "$JNILIBS_DIR/arm64-v8a" "$JNILIBS_DIR/armeabi-v7a" "$JNILIBS_DIR/x86_64"

(
  cd "$SRC_DIR"
  echo "--> arm64-v8a"
  CGO_ENABLED=0 GOOS=linux GOARCH=arm64 go build -trimpath -ldflags="-s -w" -o "$JNILIBS_DIR/arm64-v8a/libp2ptun.so" .

  echo "--> armeabi-v7a"
  CGO_ENABLED=0 GOOS=linux GOARCH=arm GOARM=7 go build -trimpath -ldflags="-s -w" -o "$JNILIBS_DIR/armeabi-v7a/libp2ptun.so" .

  echo "--> x86_64 (模拟器)"
  CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags="-s -w" -o "$JNILIBS_DIR/x86_64/libp2ptun.so" .
)

ls -lh "$JNILIBS_DIR"/*/libp2ptun.so
echo "==> Done."
