# R1-a 模拟器走查 — 归档索引（result.md）

> 对应 QA 排查清单：`qa/R1-a-排查问题清单（QA 模拟器）.md`（v1.0，2026-12-22）。
> 采集：D1/D2 于 1.28.7(84)（APK sha `24d8d9b5…6bcf`）；D3/D4/D5/A11Y 与 DF-06/TD-05a 复验于 1.28.8(85)（APK sha `3017592a…fe0b`）；设备 `emulator-5554` / AVD `ciyi_test` / Android 15-API35 / 基线 7 文件（`base-files.sha256`）。
> 工作目录（含截图 png / raw XML / base.tar，**不入库**）：`A:\projects\ciyi_qa_work\sim-20261220\R1-a\`。
> 归档（本目录）：全部 `*.nodes.txt` / `*.log` / `*.txt` / `*.sha256` 文本；`base.tar`、`*.xml`、`*.png` 留工作目录。

## 条目 → 证据映射

| 条目 | 结论 | 主要证据（本归档相对路径 / 跨归档） |
|------|------|----------------------------------------|
| R1-DATA-01（DF-06，P0） | 85 verified（2/2 不崩+降级+恢复+统计一致） | 发现（84）：`UI/r1-td05a/t05a2-run1-crash-logcat.txt`、`t05a-run2-crash-logcat.txt`、`t05a*`；85 复验：`../RV-85/df06/`、`../RV-85/result.md` |
| R1-UI-01（P1）横屏+横幅细条 | open | `UI/r1-t11obs/obs1-landscape-*.nodes.txt`、`../T11-R/v5/` |
| R1-UI-02（P1）短屏+横幅 49px | open | `UI/r1-t11obs/obs2-short-screen.nodes.txt`、`../T11-R/v3/` |
| R1-UI-03（P1）手势说明压横幅 | open | `UI/r1-t11obs/obs1-*.nodes.txt`、`obs2-short-screen.png`（png 工作目录）、`../T11-R/v3,v5` |
| R1-UI-04（=TD-05a，P2） | confirmed（85 RV-85：覆盖层标题 [274,1955][806,2021] vs 卡背提示 [182,1959][315,2025] 交叠；BottomBar 同锚点） | `../RV-85/df06/*.nodes.txt`、`../RV-85/result.md` §1/§2.4；初现 `UI/r1-td05a/t05a_run2*` |
| R1-TXT-03（P2）词表 hint 误导 | open | `D3/g3-newimports.nodes.txt`、`d3-run5.log`（png 工作目录） |
| R1-TXT-04（P2）导入入口文案混淆 | open | `D4/e0-import-page.nodes.txt`、`d4-explore.log`；`D3/b0-drawer.nodes.txt`、`f4-drawer-bottom.nodes.txt` |
| R1-A11Y-01（P2）下移词性 103px<48dp | open | `UI/sweep-default/07-settings-bottom.nodes.txt` |
| R1-TXT-05（观察）超长库名顶栏省略 | 观察 | `D3/a0-feed-front.nodes.txt`、`b0-drawer.nodes.txt` |
| D3 长文本负结果 | 无截断/溢出；背面可滚动 | `D3/{a0-feed-front,a1-feed-back,f0-long-front,f1-long-back,h0..h3,f2-run-front,f3-run-back,f5-folders}.nodes.txt`、`d3-run1/2/3/4.log`、`fixture/fixture-expect.txt` |
| D4 本地提醒/备份/卡片夹/统计/空态/升级 | 无缺陷 | `D4/{s3-reminder-expanded,s4-backup-expanded,s5-reminder-rows,s6-time-picker,s7-backup-rows,f0-folders-baseline,g0-stats-baseline,e1-settings-top}.nodes.txt`、`d4-run*.log`、`d4-upgrade.log`、`d4-empty.log`、`fixture-empty/fixture-expect.txt` |
| D4 首启引导（新装） | 正常流程 | 工作目录 `perf-20261221/manual/{first-launch,init-feed}.nodes.txt`、`prep.log`、`step2-init.log` |
| D5 观感抽样（主观，不编数字） | 无 ANR/冻屏/FATAL；量化见 BM 基线 | `D5/d5-sample.log`、`s0..s9.nodes.txt`、`probe-bm05*.log` |
| A11Y 离线扫描 | 见 R1-A11Y-01 + 负结果 | 工作目录 `tools/r1a-a11y-scan.cjs` 输出（本次运行结果记于清单 §2） |

## 设备终态

release 85（sha `3017592a…fe0b`）、7 文件与基线 IDENTICAL、unroot（uid=2000）、screen_off_timeout=60000 / stay_on_while_plugged_in=0、fatal 0（收尾见 `perf-20261221/wrapup/post-final.txt`）。
