#!/usr/bin/env bash
# 词忆 ciyi - 一键构建 Release APK (macOS / Linux / Git Bash)
set -euo pipefail

cd "$(dirname "$0")"

# ---------- JDK ----------
if [ -z "${JAVA_HOME:-}" ]; then
  for cand in \
    "/a/Apps/jdk-17.0.2" \
    "/usr/lib/jvm/java-17-openjdk-amd64" \
    "/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home"; do
    if [ -x "$cand/bin/java" ]; then export JAVA_HOME="$cand"; break; fi
  done
fi
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
  echo "[错误] 未找到 JDK 17，请安装并设置 JAVA_HOME" >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"

# ---------- Android SDK ----------
if [ -z "${ANDROID_HOME:-}" ] && [ ! -f local.properties ]; then
  for cand in "$LOCALAPPDATA/Android/Sdk" "/a/Apps/android-sdk" "$HOME/Android/Sdk"; do
    if [ -d "$cand/platforms" ]; then
      export ANDROID_HOME="$cand"
      sdk_unix=$(echo "$cand" | sed 's|^\([A-Za-z]\):|'"'"'\1'"'"'|; s|\\|/|g')
      echo "sdk.dir=$sdk_unix" > local.properties
      break
    fi
  done
fi
if [ -z "${ANDROID_HOME:-}" ] && [ ! -f local.properties ]; then
  echo "[错误] 未找到 Android SDK，请设置 ANDROID_HOME" >&2
  exit 1
fi

export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$PWD/.gradle-home}"

version=$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)"[[:space:]]*$/\1/p' app/build.gradle.kts)
if [ -z "$version" ]; then
  echo "[错误] 未找到应用 versionName" >&2
  exit 1
fi
apk="dist/ciyi-${version}-dev.apk"

echo "[1/2] 构建 Release APK ..."
./gradlew :app:testDebugUnitTest :app:assembleRelease --console=plain --no-daemon "$@"

echo "[2/2] 输出到 dist/ ..."
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk "$apk"
echo "完成: $apk"
echo "安装时请使用 adb -s 指定目标设备。"
