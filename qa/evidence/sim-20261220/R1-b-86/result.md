# R1-b 批① 1.28.9(86) 复验 — 归档索引（result.md）

> 报告：`qa/1.28.9(86)-R1-b批①-复验记录（QA 模拟器）.md`。设备 `emulator-5554`/AVD `ciyi_test`/API35。
> 被测 APK：`dist/ciyi-1.28.9-86-release-f9935cba…505c56.apk`（sha256 `f9935cba…505c56`，10,881,478 B；新证书 SHA-256 `b0bc9cd8…2079`）。
> 工作目录（png/raw XML/base.tar 等不入库）：`A:\projects\ciyi_qa_work\sim-20261220\R1-b-86\`。

## 目录 → 内容
- `state/`：`install.log`（卸载 85→装 86→基线注入→preflight）、`deliverable-check.txt`（sha/证书/指纹/badging）、`preflight.txt`（match=YES）、`base-injected.sha256`、`base-files.sha256`。
- `reg/`：默认回归（feed1 背面/feed2 正面/drawer）、默认屏+标准横幅 `accept-before`/`accept-after`/`ignore-after`、`phase1.log`。
- `ui01/`：横屏 2340×1080 + 横幅 `landscape-front`（背面）/`landscape-back`（正面）。
- `ui02/`：短屏 1080×860 + 横幅 `short-front`（背面，无正文节点=F-86-1）/`short-back`（正面可见）。
- `probe/`：短屏背面滚动探测（`short-back-0/scroll1/scroll2`，滚动无效）、横屏背面滚动（`land-back-0/scroll1`，音标滚动后完整）、`probe.log`（采纳/忽略 clickable 160×132px）。
- `kbd/`：A 默认 392dp / B 360dp / C 横屏 / D 宽屏 1920×1200 / E font 2.08 / G 长词 psycholinguistics / H（by-product、ice cream）/ F（系统键盘 o’clock→直撇号输入、Mr.）；`set-spell.sql`、`fixture-kbd/fixture-expect.txt`。
- `wrapup/`：`wrapup.log`、`restored.sha256`、`post-final.txt`。

## 结论速记
通过：交付核对/安装、默认回归、R1-UI-01、R1-UI-03、采纳忽略 Δ0、键盘 A–E、F、G/TD-01、H、I 抽样。
待修：**F-86-1**（R1-UI-02 短屏+横幅 背面无内容，原 P1 未修）；**F-86-2**（短屏紧凑横幅说明第 2 行被裁，建议 P2）。
观察：O-86-1 横屏背面音标初态半裁可滚看全；O-86-2 拼写首格「提示」叠字（82 既有）；O-86-3 slots 8 格语义（既有）。
