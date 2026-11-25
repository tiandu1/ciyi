@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
REM ============================================================
REM  词忆 ciyi - 一键构建 Release APK (Windows)
REM  用法: 双击本文件，或在项目根目录执行 build-apk.bat
REM ============================================================

cd /d "%~dp0"

REM ---------- 1. 定位 JDK 17+ ----------
if defined JAVA_HOME goto :have_java
for %%J in (
  "A:\Apps\jdk-17.0.2"
  "C:\Program Files\Android\Android Studio\jbr"
  "C:\Program Files\Java\jdk-17"
  "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-17.0.2+8"
) do (
  if exist "%%~J\bin\java.exe" (
    set "JAVA_HOME=%%~J"
    goto :have_java
  )
)
echo [错误] 未找到 JDK 17。请安装 JDK 17 并设置 JAVA_HOME。
exit /b 1

:have_java
set "PATH=%JAVA_HOME%\bin;%PATH%"

REM ---------- 2. 定位 Android SDK ----------
if not "%ANDROID_HOME%"=="" goto :have_sdk
if exist "local.properties" goto :have_sdk
if exist "%LOCALAPPDATA%\Android\Sdk\platforms" (
  set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
  > local.properties echo sdk.dir=%LOCALAPPDATA:\=/%/Android/Sdk
  goto :have_sdk
)
if exist "A:\Apps\android-sdk\platforms" (
  set "ANDROID_HOME=A:\Apps\android-sdk"
  > local.properties echo sdk.dir=A\:/Apps/android-sdk
  goto :have_sdk
)
echo [错误] 未找到 Android SDK。请设置 ANDROID_HOME，或安装 SDK 到 Android Studio 默认位置。
exit /b 1

:have_sdk
if "%GRADLE_USER_HOME%"=="" set "GRADLE_USER_HOME=%~dp0.gradle-home"

set "VERSION="
for /f "tokens=3" %%V in ('findstr /r /c:"^[ ]*versionName[ ]*=" "app\build.gradle.kts"') do set "VERSION=%%~V"
if not defined VERSION (
  echo [错误] 未找到应用 versionName。
  exit /b 1
)
set "APK=dist\ciyi-%VERSION%-dev.apk"

echo.
echo [1/2] 构建 Release APK ...
call gradlew.bat :app:testDebugUnitTest :app:assembleRelease --console=plain --no-daemon %*
if errorlevel 1 (
  echo [错误] 构建失败，请查看上方日志。
  exit /b 1
)

echo.
echo [2/2] 输出到 dist\ ...
if not exist dist mkdir dist
copy /y "app\build\outputs\apk\release\app-release.apk" "%APK%" >nul
if errorlevel 1 (
  echo [错误] 复制 APK 失败。
  exit /b 1
)
echo.
echo 完成: %APK%
echo 安装时请使用 adb -s 指定目标设备。
endlocal
