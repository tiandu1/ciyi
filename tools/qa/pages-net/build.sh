#!/usr/bin/env bash
# 编译 NetProbe.java → dex jar（JDK17 javac --release 8 + Android build-tools d8）
# 用法: bash tools/qa/pages-net/build.sh [输出 probe.jar 路径]
# 环境变量可覆盖：JDK_BIN（默认 A:/Apps/jdk-17.0.2/bin）/ D8（默认取 ANDROID_SDK 最新 build-tools）/ ANDROID_JAR（默认取最新 platforms/*/android.jar）/ ANDROID_SDK（默认 /a/Apps/android-sdk）
set -eu
SELF="$(cd "$(dirname "$0")" && pwd -W)"
OUT="${1:-$SELF/probe.jar}"
SDK="${ANDROID_SDK:-/a/Apps/android-sdk}"
SDK_W="$(printf '%s' "$SDK" | sed 's|^/a/|A:/|')"
JDK_BIN="${JDK_BIN:-A:/Apps/jdk-17.0.2/bin}"
D8="${D8:-$(ls "$SDK"/build-tools/*/d8.bat 2>/dev/null | tail -1 | sed 's|^/a/|A:/|')}"
ANDROID_JAR="${ANDROID_JAR:-$(ls "$SDK"/platforms/*/android.jar 2>/dev/null | tail -1 | sed 's|^/a/|A:/|')}"
CLASSES="$(dirname "$OUT")/classes"
rm -rf "$CLASSES"; mkdir -p "$CLASSES"
MSYS_NO_PATHCONV=1 "$JDK_BIN/javac.exe" --release 8 -d "$CLASSES" "$SELF/NetProbe.java" 2>&1 | tail -5
MSYS_NO_PATHCONV=1 "$D8" --release --lib "$ANDROID_JAR" --output "$OUT" "$CLASSES/NetProbe.class" 2>&1 | tail -5
echo "probe.jar=$OUT sha256=$(sha256sum "$OUT" | awk '{print $1}') bytes=$(wc -c < "$OUT" | tr -d ' ')"
echo "android.jar=$ANDROID_JAR d8=$D8"
