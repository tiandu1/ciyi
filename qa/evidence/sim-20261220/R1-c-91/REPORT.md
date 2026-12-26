# ciyi 1.29.1(91) 验证简报（QA · 模拟器）— 2026-12-26

> 口径：PM seq=1067（91 已复核推 main + Release v1.29.1-91 含 latest.json；packs 真实公网验已先收尾，见 `qa/R1-c-90-验证简报（QA）-20261226.md` §11）。设备 emulator-5554（Android 15），`adb root`。
> 被测件：Release v1.29.1-91 / commit `e7f149b`；APK `dist/ciyi-1.29.1-91-release-394fb94f…1034.apk`（9,855,218 B）。
> 结论：**K0 通过；WS6/A 应用内更新流（U1–U12、U14）通过**（QA 本地 HTTPS 端点接管生产路径 + 真实 91 APK 载荷）；**U10 未知来源引导→授权→返回续装→FileProvider→系统安装器→UPDATE→InstallSuccess 实测通过**；**F-90-1 免崩修/O-90-1/公告 静态核对通过**；**披露④：90→91 应用内升级不可用（F-90-1，须手动覆盖）——U11 not-run**；真实公网 `latest.json` 主机拉取 200 并与 91 APK 一致，91 实机真实端点检查本次因本网络 github.com 间歇不可达未成功（两次尝试，如实记录）；U13（ReadyToInstall 强杀）| U15（真机 D-A3 老板）not-run。无新增阻塞缺陷。
> 收尾：05:47 还原 91 干净基线（7 文件 IDENTICAL / chown left=0 / preflight 91 match=YES / finalize --rooted / uid=2000 / fatal=0 / 无 qa_* / DNAT·CA·端点全撤）。

## 1. 结果总表
| 项 | 结果 | 证据（工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-c-91\`） |
|---|---|---|
| K0 出件核对（sha/证书/6 权限/FileProvider/覆盖 7 文件/preflight/wcag） | ✅ PASS | `state/install91.log`、`state/deliverable-check.txt`、`state/{before,after}-install.sha256`、`state/preflight.out`、`a11y/wcag-91-full.md` |
| F-90-1 免崩修 / O-90-1 / 公告（静态） | ✅ 通过 | `state/static-f901.txt` |
| U1/U3-1 自动检查 + 弹窗 | ✅ PASS | `ws6/ws6-a.log`、`ws6/u1-auto-dialog.nodes.txt` |
| U7 下载 → ReadyToInstall（pending/缓存无 .part） | ✅ PASS | `ws6/ws6-a.log`、`ws6/u7-ready.nodes.txt`、`ws6/cache-updates.txt` |
| U10 未知来源引导→授权→返回续装→系统安装器→UPDATE→InstallSuccess | ✅ PASS | `ws6/ws6-a.log`、`ws6/u10-a.nodes.txt`、`ws6/u10-b.nodes.txt`、`ws6/u10-installer.png`（系统安装器 "Do you want to update this app?" CANCEL/UPDATE） |
| U6 下载取消（slow 20%→取消→回 Available、无 .part） | ✅ PASS | `ws6/ws6-b.log`、`ws6/u6-*.nodes.txt` |
| 设置卡 U1（标题/开关/当前版本 1.29.1 (91)/检查更新/文案声明） | ✅ PASS（`card bad=0`） | `ws6/ws6-b.log`、`ws6/u1-card.nodes.txt` |
| U5 uptodate / U5b unsupported | ✅ PASS | `ws6/u5-uptodate.nodes.txt`、`ws6/u5b-unsupported.nodes.txt` |
| U8 sha256 错拒 / U9 size 错拒 | ✅ PASS | `ws6/u8-badhash.nodes.txt`、`ws6/u9-badsize.nodes.txt` |
| U3-2 24h 节流（近期 0 请求；=1 请求+弹窗+last_attempt） | ✅ PASS | `ws6/u3-recent.nodes.txt`、`ws6/u3-expired.nodes.txt` |
| U2 开关关=零网络 | ✅ PASS | `ws6/u2-switch-off.nodes.txt` |
| U12 备份不含更新 prefs | ✅ PASS（`backup-no-updates bad=0`） | `ws6/ws6-c.log`、`ws6/u12-export.json`（留工作目录） |
| U14 网络审计（端点日志+静态） | ✅ PASS（范围见 §5） | `ws6/net-audit.txt`、`ws6/net-audit-static.txt`、`ws6/ws6-requests.log` |
| 真实公网 latest.json | 主机 ✅ / 实机 ⚠ 网络阻断 | `ws6/latest-public.{json,txt}`、`ws6/real-latest.log`、`ws6/real-latest-card.nodes.txt` |
| 收尾终态 | ✅ PASS | `wrapup/wrapup.log`、`wrapup/restored.sha256`、`wrapup/preflight.out`、`wrapup/post-final.txt` |

## 2. K0 出件核对（05:20）
- 主机：sha `394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034` / **9,855,218 B**（match=YES）；apksigner 证书 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`；aapt2 `com.ciyi.app` **91 / 1.29.1** / targetSdk 37 / 非 debuggable；权限 6：POST_NOTIFICATIONS、RECEIVE_BOOT_COMPLETED、RECORD_AUDIO、INTERNET、**REQUEST_INSTALL_PACKAGES**、DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION（`update-perms --expect 6` bad=0）。
- FileProvider（xmltree）：`androidx.core.content.FileProvider`、exported=false、authorities=`com.ciyi.app.fileprovider`、grantUriPermissions=true、meta-data `android.support.FILE_PROVIDER_PATHS → @xml/update_paths`。
- wcag v2：`TOTAL=168 FAIL=0`。
- 设备：装前 90/1.29.0 + 基线 7 文件 IDENTICAL → `install -r 91` Success → **91/1.29.1**、设备 APK sha=`394fb94f…`、**7 文件 IDENTICAL**（升级保留数据）；`dumpsys package` 见 FileProvider 组件与 INTERNET/REQUEST_INSTALL_PACKAGES；`preflight R1-c-91 --apk-sha256 394fb94f…` → match=YES。

## 3. F-90-1 免崩修 / O-90-1 / 公告（静态 @ e7f149b，`state/static-f901.txt`）
- `UpdateInstaller.canRequestPackageInstalls()` 包 try/catch（`catch (SecurityException)` + `catch (Exception)`）；新增 `hasInstallPermissionDeclared()` / `hasFileProvider()`；`UpdatePolicy.installRoute`（`installRoute(!inAppInstallDeclared || !fileProviderReady) → MANUAL_DOWNLOAD`；已声明未授权→REQUEST_UNKNOWN_SOURCES；否则 LAUNCH）；`FileProvider.getUriForFile`/startActivity 捕获 IllegalArgumentException/SecurityException/Exception → `MANUAL_UPDATE_MESSAGE`「请到 Release 页手动下载新版覆盖安装」；`MainViewModel.continueInstall`（1202）与 `resumePendingInstall`（1221-1226）均走能力检查。
- 单测：`UpdatePolicyTest.installRouteFallsBackToManualDownloadWhenInstallCapabilityMissing`、`UpdateWiringTest.installCapabilityMissingNeverCrashesAndGuidesManualDownload`。
- O-90-1：`FeedScreen.kt:1555 Text("导入词本")`（无「导入自定义词本」）。
- 公告：CHANGELOG 91 含「90 用户请手动下载 91 APK 覆盖安装，应用内安装能力自 91 起可用（90 无 REQUEST_INSTALL_PACKAGES/FileProvider，不在 90 端修，老板裁定不重发 90）」；README/使用与构建说明/交接文档 §8 同步。
- **F-90-1 实机验证（91 侧）**：91 上声明了权限+provider，U10 全程无崩溃（appfatal=0），见 §4。

## 4. WS6 更新流设备验证（91 release + QA 本地 HTTPS 端点，`ws6/`）
> 端点：`tools/qa/ws6-serve.cjs` 以**真实 91 APK** 为载荷、manifest 标 **92 / 1.29.2**（无 92 发布件，故以 QA manifest 触发 Available）；生产路径 `github.com/.../releases/latest/download/latest.json` 由 DNAT(443→10.0.2.2:8443)+QA CA 注入接管（临时，收尾已撤）；请求日志 `ws6/ws6-requests.log`。
- **U1/U3-1 自动检查（清 ciyi_updates 冷启）**：弹窗「发现新版本 v1.29.2 (92)」/「当前版本 1.29.1 (91)」/「稍后」/「立即更新」→ `ws6-assert dialog --ver 1.29.2 --code 92` **bad=0**；prefs `last_attempt_ms` 更新（`--last-attempt-after` PASS、enabled 缺省=默认 true PASS）；服务端 `GET /tiandu1/ciyi/releases/latest/download/latest.json?t=… host=github.com ua=ciyi body=0 → 200`。
- **U7 下载**：立即更新 → 「安装包已下载并校验通过。」+「继续安装」/「稍后」；prefs `pending_apk_version=92`（PASS）；`cache/updates/update-92.apk` **9,855,218 B**、无 .part（`no-part --expect-apk update-92.apk` PASS）；端点 `GET /tiandu1/ciyi/releases/download/v1.29.2-92/…apk → 200`（流式 9.8MB）。
- **U10 继续安装（91，appops 初始 default）**：点「继续安装」→ 焦点 `com.android.settings/com.android.settings.spa.SpaActivity`（系统「安装未知应用」页含「词忆」）→ 文案路径（NeedPermission）；`cmd appops set com.ciyi.app REQUEST_INSTALL_PACKAGES allow` + BACK 返回 → **onResume 续装** → 焦点 `com.android.packageinstaller/com.android.packageinstaller.PackageInstallerActivity`；截图 `u10-installer.png`：「词忆」"Do you want to update this app?" [CANCEL][UPDATE]；点 UPDATE → `InstallInstalling` → `InstallSuccess`，`versionCode=91/lastUpdateTime` 更新；全程 appfatal=0。
- **U6 取消（slow）**：进度「正在下载 20%（2031616 / 9855218 字节）」+「取消」→ 取消 → 回「发现新版本 v1.29.2 (92)」+「立即更新」（Available）；`no-part` PASS、`cache/updates` 清空；服务端 slow apk aborted。
- **设置卡**：`ws6-assert card --copy-required` **bad=0**（应用更新 / 启动时自动检查更新 / 当前版本 1.29.1 (91) / 检查更新 / 文案含「词库包」「不上传」「只下载」）。
- **U5 uptodate**（manifest vc=91==当前）：状态「已是最新版本」；**U5b unsupported**（minSdk=99）：「当前系统版本不满足新版本要求」。**U4 手动检查**：上述 U5/U5b/U8/U9 均以设置卡「检查更新」手动触发（24h 内生效，不受节流限制）。
- **U8 badhash**（sha=0×64）：立即更新 → 重试后「下载校验失败，已删除临时文件，请重试」+「重试」；`pending_absent` PASS、`no-part` PASS。
- **U9 badsize**（size+4096）：立即更新 → 「下载文件大小不符，已删除临时文件，请重试」+「重试」；`no-part` PASS。
- **U3-2 节流**：last_attempt 近期 → 冷启 `newRequests=0`、无弹窗；置 1 → 冷启弹窗「发现新版本」+ 重新请求 latest.json + `last_attempt_ms` 更新（PASS）。
- **U2 开关关**：enabled=false + last_attempt=1 → 冷启 `newRequests=0`、无弹窗、feed 正常（卡片背面 system）；`prefs --enabled 0` PASS。
- **U12 备份不含更新 prefs**：设置→备份与换机→导出完整备份 → 新导出件 `ciyi-backup-20261225-2143.json`（5,265,786 B，schema=13）→ `ws6-assert backup-no-updates` **bad=0**（无 last_attempt_ms / pending_apk_version / ciyi_updates）。

## 5. 网络审计（U14）
- 端点服务端日志（`ws6/net-audit.txt`）：HTTP 请求 **11 条、全 GET、非 GET=0、带请求体=0（body=0 全部）**；`host` 全为 **github.com**（白名单）；路径仅 `…/releases/latest/download/latest.json`（8×，`?t=` 防缓存）与 `…/releases/download/v1.29.2-92/…apk`（3×）；UA：`ciyi`（检查）与 `Dalvik/2.1.0 (…Android 15…)`（APK 下载）；TLS 握手错 3 条（启动阶段），未形成 HTTP。
- 静态（`ws6/net-audit-static.txt` @ e7f149b）：全仓网络入口仅 `DownloadClient.kt:40`（`HttpURLConnection`、`requestMethod="GET"`、无 `setDoOutput/getOutputStream`、无 Cookie/deviceId/androidId）；白名单 5 域且仅 https；主清单 6 权限（INTERNET+REQUEST_INSTALL_PACKAGES）。
- 真实公网 `latest.json`：主机拉取 `https://github.com/tiandu1/ciyi/releases/latest/download/latest.json` → **200 / 1001 B**；`versionCode=91 / versionName=1.29.1 / sha256=394fb94f… / sizeBytes=9855218 / minSdk=26 / apkUrl=…/v1.29.1-91/…apk`，**与 91 APK sha/size 一致（match sha=true, size=true）**，changelog 320 字符、releasedAt 2026-12-26T05:05:00Z（`ws6/latest-public.{json,txt}`）。
- 91 实机真实端点自动/手动检查：本次因本网络 **github.com 间歇不可达** 失败——自动检查后设置卡状态「检查失败：无法连接网络或连接超时，请检查网络后重试」，手动「检查更新」重试为「正在检查…」→ 再次失败（`ws6/real-latest.log`、`ws6/real-latest-card.nodes.txt`；同时刻主机直连 github.com 亦 timeout/ECONNRESET）。属网络环境因素；待网络可达时/真机 D-A3 复验（预期真实 latest.json vc=91==当前 91 → 「已是最新版本」）。

## 6. 披露 / not-run（如实）
- **披露④（老板裁定口径）**：**90→91 应用内升级不可用、需手动覆盖**（F-90-1：90 无 REQUEST_INSTALL_PACKAGES/FileProvider；90 点「继续安装」崩溃，已详报 seq1050）。91 Release/CHANGELOG/README 已公告「90 用户请手动下载 91 APK 覆盖安装，应用内安装能力自 91 起可用」。→ **U11（90→91 应用内升级）not-run**（设计不可用）；本简报 K0 已验 `90→91 install -r` 覆盖保留数据（手动覆盖等价路径）。
- **U14 真实 pcap**：未抓包（端点服务端日志 + 静态入口审计替代，同 90 口径）。
- **U13（ReadyToInstall 时 force-stop 行为）**：not-run（可选边界，未阻塞）。
- **U15 真机 D-A3（老板）**：not-run（手动机上 91 覆盖 + 系统安装器/未知来源授权界面以真机为准；模拟器已验证 intent/引导/续装/安装器界面）。
- **真实公网 91 实机检查**：本次网络阻断（见 §5），待可达时/真机复验。
- 说明（QA 夹具产物，非缺陷）：因 QA manifest 为 92 而载荷为真实 91 APK，系统安装器实际「同版本更新重装 91」成功后 `pending_apk_version=92` 与 `cache/updates/update-92.apk` 在重装后残留（版本号不匹配所致）；真实 92 出件场景下 pending==installed，启动清理会清旧包（90 已验证 update 清理逻辑：`no-part`/首启清理）。

## 7. 观察（非阻塞）
- **O-91-1**：91 未知来源默认 `appops REQUEST_INSTALL_PACKAGES: default`（未授权）→ 继续安装正确走系统「安装未知应用」页（NeedPermission）；`appops allow` 后返回触发 onResume 续装成功。D-A3 真机需老板在系统设置里手动允许一次（设计如此）。
- **O-91-2**：`ws6-assert` 触控 48dp 断言在 Compose dump 无 clickable 容器时改 INFO（以源码 `heightIn(min=touchTarget)`/wiring 测试为准）——本轮 card/dialog 均 INFO 通过。

## 8. 收尾终态（05:47）
- 清测试环境：端点停止；DNAT 规则删除（nat OUTPUT 空）；CA bind mount umount（zygote 145）；`/data/local/tmp/qa_cacerts` 删除；无 seam/外部 files 残留。
- 还原 91 基线：`chown try1 left_not_owner=[0]`；7 文件 **IDENTICAL**；配置复位（1080×2340/440、font_scale 1.0、accel_rot 1、user_rot 0、screen_off_timeout 60000、stay_on 0、DARK）。
- `preflight R1-c-91` match=YES；`finalize --rooted` → `uid=2000(shell)`、pid 空、`91/1.29.1`、`fatal_after_finalize(app)=0`、无 `/data/local/tmp/qa_*`、无 `/sdcard/Download/qa-*`。**设备持 91 干净基线（未 root）**。

## 9. 产物 / 归档 / 待提交
- 工作目录：`A:\projects\ciyi_qa_work\sim-20261220\R1-c-91\`（png/raw xml/exports json/base.tar 留工作目录）；本简报 `R1-c-91/REPORT.md`。
- 仓库证据：`qa/evidence/sim-20261220/R1-c-91/`（文本：log/nodes.txt/txt/md/sha256）+ `MANIFEST.sha256` 更新。
- 待 PM 提交（QA 未 commit）：`qa/R1-c-91-验证简报（QA）-20261226.md`、`qa/evidence/sim-20261220/R1-c-91/`、`qa/evidence/sim-20261220/MANIFEST.sha256`。

## 10. 复核轮（2026-12-27 00:39–01:02）：latest.json 漏 schema 修复复核 + TD-06 91 余量 + WS7-B 抽检预备
> 口径：PM seq=1098/1103（D-A3 老板真机发现 latest.json 漏 `schema:1` → PM 补正重传 + 校验器 c550204；92 范围 a+b；QA 复核 gh-pages latest.json 200+schema=1、复核 a+b 验预备、91 余量收尾）。
- **latest.json 修复复核**：
  - 经 gh API 通道拉取 Release 91 latest.json（github.com 直连当时阻断）→ `real-latest2/latest-gh-api.json`（1016 B，sha256 `8be50b4b…295cbf`）→ PM 校验器 `tools/validate-latest-json.cjs` **PASS**：`schema=1 / vc=91 / vn=1.29.1 / size=9855218 / sha=394fb94f… / minSdk=26`，apkUrl 白名单 https。
  - **gh-pages 镜像** `https://tiandu1.github.io/ciyi/latest.json`：主机 **HTTP 200 / 1016 B（737ms）**（sha 与上件相同）→ 校验器 PASS；设备 NetProbe **200 / 1016 B ×2**（~0.8s）→ 国内可达已生效。
  - **91 实机真实端点（github.com）检查**：本窗网络仍阻断——主机直连 13+ 次 timeout/ECONNRESET（`real-latest2/host-probe.log`），设备 NetProbe github.com TCP 20s 超时 ×2（`device-netprobe.log`）→ 未取得 91 实机真实端点 UpToDate（not-run，网络因素）。**D-A3 老板真机（开梯子）已实测「检查更新」=「已是最新版本」UpToDate**（PM seq=1103 登记），修复件内容与解析口径由真机+gh 通道校验器双证。
- **TD-06 91 端余量走查（`td06/td06-91.log`，全 PASS）**：坏样本 missing-wordtags →「备份缺少字段 word_tags」、unknown-999 →「备份来自更高版本（schemaVersion=999），请升级 App 后再恢复」，均无预览、计数不变；legacy-v2 预览「1 个词库 · 1 个单词」；90 导出夹具 A 替换全部恢复 → counts `1/1/1/2/1/1/1/4/19158`、DB `7828:MANUAL`、详情 手动标记=1/删除手动回忆=1/手动 ·/语境回忆=1 → 点「删除手动回忆」→ manual=0 recalls=0；appfatal=0 → **F-89-1 在 91 端回归通过**。
- **WS7-B QA 抽检预备**：`qa/WS7-B-例句生成-QA抽检方案（QA）-20261227.md` + `tools/qa/ws7b-sample-check.cjs`（自动校验：schema/词头恰现一次/6–14 词/12–120 字符/句末标点/HTML·URL/简体 strict 繁体字表/重复/搭配；人工评审表骨架）。自测（`ws7b-selftest/`）：3 批×10 合成命中繁体「這個」、5 词短句、词头缺失、无句末标点、HTML、重复 en/zh；111 批×25=2763 合成 → `sampled=333 (12.1%)` 且两次运行 `sample.json` 完全一致（seed `f434e8f7…`）。
- **92 a+b 验预备**：`qa/92-a+b-验预备（QA）-20261227.md`（K0 92 + A1–A4 gh-pages 镜像/fallback/防缓存 + B1–B3 更新文案「更新清单无效，请稍后重试」与 packs 文案区分；A1 在现网 github 阻断+gh-pages 可达即天然场景）。
- **stray `R1-c-91/`（repo 根 2 文件）已清**：preflight-k0 副本移回 `R1-c-91/state/preflight-k0.txt` 后删除该目录（`git status` 干净）。
- **91 终态复收尾（01:02）**：`tools/r1c91-wrapup.sh` → `chown try1 left_not_owner=[0]`、7 文件 IDENTICAL、preflight 91 match=YES、finalize --rooted → uid=2000 / pid 空 / 91·1.29.1 / fatal 0 / 无 qa_* / iptables 空 / ca 145。
