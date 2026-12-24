# QA 复验工具（R1-c 89 复验 / 可复现）

> 来源：R1-b 86/87/88 至 R1-c 89 复验期间在 QA 工作目录沉淀的工具，整理入仓库 `tools/qa/` 便于复现。
> 全部为 **模拟器（AVD `ciyi_test` / `emulator-5554`）+ 主机脚本**；默认 QA 工作目录 `QA_ROOT=/a/projects/ciyi_qa_work/sim-20261220`（`QA_ROOT_W=A:/projects/ciyi_qa_work/sim-20261220`，用于 adb push/Windows 侧路径）。
> 依赖：`$QA_ROOT/tools/r1a-lib.sh`（复用 rv83-lib：adb/UI dump 等）、`$QA_ROOT/tools/r1b87-pick.cjs`（节点 pick）、`$QA_ROOT/tools/sop.sh`（preflight/finalize）、`$QA_ROOT/tools/mf-check.sh`（MANIFEST 复核）；设备需 `adb root`（`su 0` 可用）、已装被测 APK、T11-R 夹具 / RV-85 基线包位于 `$QA_ROOT/T11-R`、`$QA_ROOT/RV-85`。
> 说明：这些脚本只做读取/验证与（短时）夹具注入，收尾请按 `qa/R1-b-R1-c-WS5-WS6-复验预案（QA）-20261222.md` §5 固定动作复位。

## 文件

| 文件 | 用途 | 典型用法 |
|------|------|----------|
| `f881-matrix.sh` | **F-88-1 复验矩阵**（86/900/760 加横幅首屏/上滑达档位/采纳+忽略去横幅回位 + 横屏/默认/860 无横幅回归），自动断言并汇总 `TOTAL/FAILS` | `bash tools/qa/f881-matrix.sh R1-c-89/f881`（需 `adb root`；脚本自带唤醒+stayon） |
| `a11y-pages-capture.sh` | **A11Y-01 实色抽页 P1–P5 一键采集**（P4 hint 背/正 → P2 统计布局禁用箭头 + `a11y03 --labels` → P1 提醒星期 sheet/单日禁用 chip → P3 拼写键盘空输入+敲 q → P5 浅色 feed；kbd 夹具注入；结束恢复基线 DARK） | `bash tools/qa/a11y-pages-capture.sh R1-c-89`（需 `adb root`；输出 `$QA_ROOT/R1-c-89/a11y/`；88 干跑 8 组 nodes+png、fatal0/anr0） |
| `f881-assert.cjs` | F-88-1 节点断言器（`init`/`dismiss`/`land`/`default`/`nobanner`），逐项打印 PASS/FAIL 读数 | `node tools/qa/f881-assert.cjs <nodes.txt> init` |
| `wcag-contrast.cjs` | **A11Y-01 对比度核验**：解析 `Theme.kt`（Light/Dark × 4 强调色）+ WCAG 相对亮度。**口径 v2（12-23 PM 确认）**：168 项 = 128 常规文字对 + 24 `CiyiPalette.disabled` 实体 token（对 bg/surface/accentSoft）+ 16 FaintHint（实为 `CiyiMuted` 不透明，对 bg/surface）；装饰分隔线 `Alpha.faintHint=0.45` 非文字→另列不计。`--legacy-alpha` 复现 88 旧口径（alpha 0.38/0.45 合成，192 项）作历史对照 | `node tools/qa/wcag-contrast.cjs [Theme.kt] [--md] [--legacy-alpha]`（默认取仓库 `app/.../Theme.kt`；FAIL=0 时退出码 0） |
| `r1c-assert.cjs` | R1-c 89 逐项节点断言：`txt01/02/03/04`、`df07`、`ui04`、`a11y02/03`、`td02`、`touch-scan`、`a11y01`（调 wcag-contrast v2 判 FAIL=0） | `node tools/qa/r1c-assert.cjs a11y01`；`node tools/qa/r1c-assert.cjs txt03 <nodes.txt>` |
| `r1c-td06-lib.sh` | TD-06 DB/prefs 快照（计数+明细+表 digest）与基线还原 | `source` 使用（见 `r1c-td06-prep.sh`） |
| `r1c-td06-prep.sh` | TD-06 夹具 A 构建设备流程（手动回忆 + 提交（1–2 张，脚本按 progress 重试）+ 标签 qatag + 卡片夹 qafolder + 放入 1 词）并输出快照 | `bash tools/qa/r1c-td06-prep.sh R1-c-89/td06-prep` |
| `r1c-td06-compare.sh` | TD-06 快照语义对比（忽略 db/prefs 原始 sha 与时间戳） | `bash tools/qa/r1c-td06-compare.sh A.snapshot B.snapshot` |
| `make-td06-fixtures.cjs` | TD-06 坏样本夹具生成（缺字段/legacy v2/截断/类型错/语义坏行/未知高版本/过旧版本，sha 重算） | `node tools/qa/make-td06-fixtures.cjs <RV-85/df08/samples> <outdir>` |
| `pages-net/NetProbe.java` | **D-B2 网络预测探针**（设备内 `app_process` 运行，分段计 DNS/TCP/TLS/HTTP，8s 超时） | 由 `build.sh`/`run.sh` 调用 |
| `pages-net/build.sh` | 编译 NetProbe → `probe.jar`（JDK17 `javac --release 8` + build-tools `d8`；可覆盖 `JDK_BIN`/`D8`/`ANDROID_JAR`） | `bash tools/qa/pages-net/build.sh [out.jar]` |
| `pages-net/run.sh` | 模拟器 NAT 实测（冷启×10/突发×10/不可解析/关闭端口/失败重试），跑后清 `/data/local/tmp/qa_net` | `bash tools/qa/pages-net/run.sh <outdir> [url]` |
| `pcap-hosts.cjs` | **WS6/A 网络审计 pcap 解析**：提取 DNS QNAME / TLS ClientHello SNI / 外网目的端点（过滤本地/私网）；`--baseline` 差分、`--allow` 白名单核对（仅 HTTPS 443、无明文 80）、`--json`；`--selftest [keep.pcap]` 合成自测 | `node tools/qa/pcap-hosts.cjs capture.pcap --baseline base.pcap --allow github.com,objects.githubusercontent.com,release-assets.githubusercontent.com,tiandu1.github.io,raw.githubusercontent.com` |
| `ws6-assert.cjs` | **WS6/A 断言器**：`prefs`（ciyi_updates enabled/last_attempt_ms/pending）、`card`（应用更新卡）、`dialog`（新版弹窗）、`update-perms --expect 4\|5\|6`（权限分阶段）、`backup-no-updates`、`no-part`（updates 缓存无 .part）、`visible/absent` | `node tools/qa/ws6-assert.cjs prefs $QA_ROOT/.../ciyi_updates.xml --enabled true --last-attempt-recent 2` |

## 调用约定
- 表中 `bash tools/qa/...` / `node tools/qa/...` 均指**仓库根目录（`A:\projects\ciyi` / `/a/projects/ciyi`）**下的脚本路径；也可从任意目录用绝对路径调用（如 `bash /a/projects/ciyi/tools/qa/f881-matrix.sh R1-c-89/f881`）。
- 数据/工作目录由 `QA_ROOT` 控制（默认 `/a/projects/ciyi_qa_work/sim-20261220`）；输出子目录参数（如 `R1-c-89/f881`）相对 `QA_ROOT` 解析。
- 设备命令（f881-matrix / r1c-td06-prep / pages-net run）需：`adb root` 生效、已装被测 APK、并先唤醒+常亮（f881-matrix 已内置；其它脚本请先 `svc power stayon true` + `input keyevent 224` + `wm dismiss-keyguard`）。

## 可复现性说明
- 脚本内的 QA 根目录/设备序列号/工具链路径均可用环境变量覆盖：`QA_ROOT`、`QA_ROOT_W`、`ADB`、`SERIAL`、`JDK_BIN`、`D8`、`ANDROID_JAR`、`ANDROID_SDK`。
- `probe.jar` 构建可复现（同源同工具链 sha256 一致：`dafa1a84…aac0`，3030 B）。
- `wcag-contrast.cjs` 输出可复现（纯计算，读 `Theme.kt`）；88 基线全表见 `qa/R1-c-复验预案细化（QA）-20261223.md` §3。
- `f881-matrix.sh` 在 88 实机试跑基线：`TOTAL=15 FAILS=4`（d900-accept/ignore、d760-accept/ignore），见 `qa/R1-c-复验预案细化（QA）-20261223.md` §8；89 期望 `FAILS=0`。
