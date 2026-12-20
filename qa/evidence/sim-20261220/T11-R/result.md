# 1.28.7(84) T11-R 回归记录 — 刷卡页「自适应建议」横幅遮挡首卡文字修复

> 任务来源：项目管理员 seq=452（1.28.7(84) 发版通知 + T11-R 按已确认口径 v1 上机；口径见 `qa/T11-R-横幅遮挡回归口径草案-20261220.md`，PM seq=439 确认 §8 六项）。
> 环境：模拟器 AVD `ciyi_test`（`emulator-5554`，Android 15/API 35，1080×2340，440dpi，TZ `GMT`；冷启 22:43）；仅绑 emulator-5554，未碰真机。
> APK：`dist/ciyi-1.28.7-84-release-24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf.apk`（10,865,094 B，sha256 `24d8d9b5…6bcf`）；设备 `base.apk` sha match=YES（`pre84/preflight.txt`）。
> 时间：2026-12-20 22:45–23:23（host +0800）；工作目录 `A:\projects\ciyi_qa_work\sim-20261220\T11-R\`。
> **结论性质：1.28.7(84) 本地模拟器结论（非真机结论）。**

## 结论

**T11 修复通过（核心断言 A1/A3/A6/A8 在 默认 / 小屏 / 大字体 / crowded / 浅色 各态全 PASS；C0 对照在 1.28.6(83) 复现叠字证明夹具有效）。** 短屏 1080×860 与横屏两态因屏高被横幅占满，卡面内容被裁出/压成细条 → 相应断言如实记 not-run（视口限制）并作为观察项报 PM；动画过渡帧 not-run（连拍帧率不足）。

| 项 | 结果 | 说明 |
|----|------|------|
| C0 对照（1.28.6(83)） | **复现成功** | 横幅外扩底 853 > 词头 top 456（重叠 397px；语义节点口径 820 > 456，重叠 364px）→ 夹具有效 |
| 换装 1.28.7(84) | 通过 | `install -r` Success；preflight `versionCode=84 / versionName=1.28.7`、base.apk sha `match=YES`；`snap84` 7 文件哈希 == 83 基线（`diff IDENTICAL`） |
| V0 默认 1080×2340@440（DARK） | **通过** | 背/正/另一张卡：A1 gap 66px、A2 196/275/224px、A4 22px；DB 计数不变（未提交）；FATAL 0 ANR 0 |
| V1 小屏 720×1280@320 | **通过** | 正/背：A1 gap 48px（24dp）、A2 162/118px、A4 16px（8dp） |
| V2 大字体 font_scale 1.3 | **通过** | 背/正：横幅变高（外扩 551px），A1 gap 66px、A2 170/224px |
| V3 短屏 1080×860（≈313dp < 320dp → shortViewport） | **部分 / not-run（视口限制）** | A4/A5 PASS；卡面内容区仅 49px，词头/音标被裁出节点树 → A1/A2/A3 **not-run**；观察：常驻手势说明覆盖横幅按钮行 |
| V4 crowded 1080×1400（≈509dp，命中 crowdedFace） | **通过** | 背/正：A1 gap 22px（8dp，顶距 0 分支仍预留）；A2 N/A（crowded 音标行让位）；A4 22px |
| V5 横屏 2340×1080 | **正面通过 / 背面 not-run + 观察** | 正：A1 66px、A2 83px、A4 22px PASS；但词头/音标被压成 33px/16px 细条；背：内容零高度（无节点）→ A3 **not-run** |
| V6 浅色 LIGHT 主题 | **通过** | 背/正：A1 gap 66px、A2 164/224px；对比度目视正常（基线 DARK 已由 V0–V5 覆盖） |
| V7 出现/消失动画 | 稳定态通过；**过渡帧 not-run** | 连拍 45/24 帧（约 1.07s/1.0s 一帧）仅捕到「载入页 → 无横幅稳定态 → 横幅稳定态（出现）」与「横幅稳定态 → 无横幅稳定态（消失）」；mp4 留证；after-exit 词头回 456（占位回收） |
| V8 采纳 | **通过** | 横幅消失；词头 top 456 = baseTop（Δ0px）；prefs `daily_new_limit=5 / daily_review_limit=58`；重启进程 `banner_seen=0` |
| V9 忽略 | **通过** | 横幅消失；词头 top 456；prefs 10/50 不变；同会话不再现；重启后建议再现（预期语义，记观察） |
| 收尾 | 通过 | `restore verified: 7 files identical`（restore-diff 0 B）；`finalize --rooted`；终态 uid=2000、pid 空、84/1.28.7、配置复位、Download 无新增残留、`/data/local/tmp` 无 `qa_*` |

---

## 0. 环境、夹具与换装

| 项 | 结果 | 证据 |
|----|------|------|
| 换装前 (1.28.6(83)) | preflight 22:45:48：`versionCode=83 / versionName=1.28.6`，base.apk sha `8eade6d9…cd2e` match=YES；`adb root 生效` | `preflight.txt` |
| 83 基线快照 (22:46:03) | `base.tar` sha256 `07dd9cad…e74b`（7,778,816 B）；7 文件哈希：`ciyi.db e28fc366…`、`-shm d81f1604…`、`-wal c92beb14…`、`backups ×3`（`5f42df8f…`/`14ee40e9…`/`543a9ed7…`）、`ciyi_prefs.xml c18f2de0…`（4903 B）；`HAS_BACKUPS_DIR=yes` | `base-files.sha256`、`base.tar.sha256`、`base.meta`、`base.ls.txt`、`cmd.log` |
| 81 基线 prefs 要点 | `current_bank=1`（四级）、`core_only=true`（只学核心词）、`hide_meaning_first=true`、`show_phonetic=true`、`theme_mode=DARK`、`daily_new_limit=0`、`daily_review_limit=0`、`adaptive_suggestions_enabled` 缺键（默认 true） | `base-extract/shared_prefs/ciyi_prefs.xml` |
| 夹具·设置（应用内 UI） | 设置→学习队列：`每日新词上限=10 个`、`每日复习上限=50 个`（UI 选项 0/10/20/50 与 0/50/100/200）；回读 prefs `daily_new_limit=10 / daily_review_limit=50`；夹具 prefs sha `76af7c26…`（5071 B；较基线另多 3 键：`adaptive_suggestions_enabled=true`、`show_senses=true`、`recall_direction=FORWARD`，由应用持久化设置时写入） | `fixture/apply.log`、`fixture/ui-settings-84.{xml,nodes.txt,png}`、`fixture/prefs-fixture.xml` |
| 夹具·DB 注入 | `ciyi-fixture.db`（5,361,664 B，sha `be166fbf…`）= 基线库 + bank 1 的 400 个 tier=1 核心词 progress（`state=2, lapses=0, due_at=now−1h, last_review_at=now−24h, last_grade=4`）+ 30 条近 30 天 `review_log`（`grade=5`，`at=now−k×3600s`）；push → `su 0 cp` → 删 `-wal/-shm` → `chown u0_a149` → `chmod 660` → `restorecon`；设备 sha == host `match=YES`；`progress|review_log = 400|30` | `fixture/ciyi-fixture-expect.txt`、`fixture/inject.log`、`fixture/db-fixture-ls.txt` |
| 期望建议（AdaptiveEngine 规则 1 镜像） | overdueBacklog=400、hasEnoughSignal=true（30≥20）、perDay=50 → `days=400/50=8.0 > 7` → `proposedNewLimit=round(10×0.5)=5`、`proposedReviewLimit=max(50, ceil(400/7)=58)=58`、confidence=NORMAL；reason=「积压约 400 词、按当前节奏要 8 天才清得完；建议先少学或不学新词，把复习量提上来。」 | `fixture/ciyi-fixture-expect.txt` |
| C0 对照（1.28.6(83)，22:52–22:55） | 冷启 15.4s，banner_seen 3.5s；横幅语义节点 `每日队列自适应建议：积压约 400 词、按当前节奏要 8 天才清得完…`，文本与期望**逐字一致** → 夹具有效；**叠字复现**（见 §1） | `control-1286/c0.log`、`c0-ui.xml`、`c0-ui.assert.txt`、`c0.png` |
| C0 后还原 | `sop.sh restore T11-R` 22:55:50：`restore verified: 7 files identical` | `cmd.log` |
| 换装 1.28.7(84) (22:56:18) | `install -r …24d8d9b5….apk` → `Performing Streamed Install / Success` | `install.log` |
| 84 preflight (22:56:22) | `versionCode=84 / versionName=1.28.7 / minSdk=26 / targetSdk=37`；`firstInstallTime=2026-11-14 06:04:56`（未变 → 数据保留）；`base.apk` `device_sha256=24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf` = expected `match=YES` | `pre84/preflight.txt` |
| 84 基线快照 (22:56:33) | `snap84/base-files.sha256` 与 `T11-R/base-files.sha256`（83 基线）**逐行 IDENTICAL**（7 文件哈希相同）；`snap84/base.tar` sha `00dc0860…` | `snap84/base-files.sha256`、`wrapup/post-restore-rooted.txt` |
| 84 夹具重建 (22:57–22:58) | UI 设 10/50（`limits check: new_limit_10=YES review_limit_50=YES`）；注入同 `ciyi-fixture.db`（device sha match=YES，`progress|review_log=400|30`）；prefs sha `76af7c26…` 与 83 夹具一致 | `fixture/apply.log`、`fixture/inject.log` |

---

## 1. 判定口径与 C0 对照（1.28.6(83)）

**节点/外扩口径**：`AdaptiveSuggestionBanner` 的语义节点 bounds 是 `padding(md=12dp)` 之后的**内容区**（`inner`）；可视底色块 = `inner` 四边外扩 `md`（440dpi=33px，320dpi=24px）= `outer`。断言采用更严格的 **`outer.bottom`**（同时给出 inner 口径）。核实：各态 `outer.top == headerBottom + 8dp`（V0 434=412+22；V1 290=274+16；V4 379=357+22；V5 364=342+22；V6 434=412+22），与容器 `padding(top = headerHeight + 8dp)` 吻合。
**间隙**：常规态 WordPage 顶距 = `headerHeight + bannerInset(H+16dp) + 16dp` → `outer.bottom → 词头 top` 恒为 **24dp**（440dpi 66px；320dpi 48px）；crowded / 短视口（顶距 0 分支）= `headerHeight + bannerInset` → **8dp**（22px）。
**断言**：A1 `banner.outer_bottom ≤ wordHead.top`（正）；A2 `≤ phonetic.top`；A3 `≤ contentTop`（背面首内容=词头）；A4 `banner.outer_top ≥ headerBottom`；A4b `outer_top == headerBottom+8dp`；A5 在屏内；A6 采纳/忽略后 `wordHead.top == baseTop ±1px`；A8 全流程 FATAL/ANR 0、文案/阈值/语义未变。

**C0 对照实测（1.28.6(83)，信封/文本一致）**
- 横幅 inner [94,467][986,820] → outer [61,434][1019,853]；顶栏底 412（outer top 434 = +8dp ✓）。
- 词头「system」（背面）[88,456][390,569]；音标「/ˈsistəm/」[216,586][377,652]（同布局取自 `c0-after-dismiss`）；释义 [88,718][992,890]。
- **A1 对照 FAIL：853 > 456 → 重叠 397px**（语义节点口径 820 > 456 → 364px）；音标 586、释义 718 同样被横幅覆盖；截图 `c0.png` 可见 system/音标/释义与横幅文案两层混叠 → **T11 复现成功、夹具有效**。
- 附带现象：83 横幅显示期间 uiautomator 节点树把「n.」压成 [88,586][94,652] 且缺「·」/音标节点（浮层覆盖下无障碍树畸变）；点「忽略」后恢复（`c0-after-dismiss`：`n.` [88,586][119,652]、`·` [163,586][172,652]、`/ˈsistəm/` [216,586][377,652]）；非缺陷，记观察。
- 无横幅基线（`c0-after-dismiss`）：词头 [88,456][390,569] → **baseTop = 456**（= 顶栏 412 + Spacing.lg 16dp=44px）。
- `fatal=0 anr=0`。

---

## 2. 矩阵结果（1.28.7(84)）

> 每态 `assert.txt` 由 `tools/t11r-assert.cjs` 由 uiautomator XML 生成；`banner` 值格式为 `inner → outer`。

### V0 默认（1080×2340@440，竖屏，font_scale 1.0，DARK）— 通过 — `v0/v0.log`

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | A1/A2/A3 gap | 判定 |
|------|---------|---------------------|--------|----------|----------|--------------|------|
| v0-1-initial（=v0-initial，续读） | 背 system | [94,467][986,820] → [61,434][1019,853] | 412 | [88,919][390,1032] | [216,1049][377,1115] | 66 / 196 / 66 | PASS（A4 22、A4b ✓） |
| v0-2-front（右滑翻正面） | 正 system | 同上 | 412 | [88,919][578,1100] | [216,1128][400,1194] | 66 / 275 / 66 | PASS |
| v0-3-other-card（下滑到上一张，不提交） | 正 government | 同上 | 412 | [88,919][659,1049] | [216,1077][485,1143] | 66 / 224 / 66 | PASS |

- DB 计数前后 `400|30|1` 不变（下滑回看不记分 ✓）；`pid=4125` 全程不变；`fatal=0 anr=0`。

### V1 小屏 720×1280@320（360×640dp）— 通过 — `v1/v1.log`

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | A1/A2 gap | 判定 |
|------|---------|---------------------|--------|----------|----------|-----------|------|
| v1-a | 正 government | [68,314][652,570] → [44,290][676,594] | 274 | [64,642][481,736] | [156,756][354,804] | 48 / 162 | PASS（A4 16=8dp、A4b 290=274+16 ✓） |
| v1-b（左滑翻背面） | 背 government | 同上 | 274 | [64,642][313,700] | [156,712][331,760] | 48 / 118 | PASS |

- `db 400|30|1`；`pid=4804`；`fatal=0 anr=0`。

### V2 大字体 font_scale 1.3（默认屏 1080×2340@440，DARK）— 通过 — `v2/v2.log`

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | A1/A2 gap | 判定 |
|------|---------|---------------------|--------|----------|----------|-----------|------|
| v2-a | 背 government | [94,467][986,952] → [61,434][1019,985]（外扩高 551px） | 412 | [88,1051][455,1138] | [226,1155][542,1244] | 66 / 170 | PASS（A4 22 ✓） |
| v2-b（右滑翻正面） | 正 government | 同上 | 412 | [88,1051][653,1181] | [226,1209][565,1293] | 66 / 224 | PASS |

- 横幅随字号换行变高（inner 高 353→485px），顶距同步增大，间隙恒 66px；`fatal=0 anr=0`。

### V3 短屏 1080×860（≈393×313dp < 320dp → shortViewport）— 部分 not-run（视口限制） — `v3/v3.log`

- v3-a（正 government）/ v3-b（背 government）：
  - banner inner [94,271][986,624] → outer [61,238][1019,657]；顶栏节点底 204（短视口无「进度详情」节点；按 `outer.top − 8dp` 反推 AppTopBar 高 216px）；navTop 728。
  - **A1/A2/A3 not-run**：卡面内容区 = 728 − (216 + 463) = **49px**，词头/音标/释义全部被裁出布局树（nodes 无任何卡片正文文本；截图 `v3-a.png` 横幅下方为空白细条）→ 无法读取 `wordHead.top` 做区间比较。
  - A4 PASS（238 ≥ 204；对反推 AppTopBar 216 则 gap 22px）；A5 横幅完整在屏内；无崩溃，`fatal=0 anr=0`。
  - **观察项（新）**：该极端短视口下，卡片层常驻手势说明「上滑提交 · 轻点选档位 · 左滑翻面 · 右滑开抽屉」（外层 Box，bottom 96dp）画到了横幅按钮行上（截图中与「采纳/忽略」[135,531][213,586] 重叠）→ 非 T11 叠字判据（不叠卡片正文），但属浮层互叠，报 PM（可归 R1-a 候选）。

### V4 crowded（1080×1400，≈393×509dp；>320dp 不走 shortViewport，高度余量不足命中 crowdedFace）— 通过 — `v4/v4.log`

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | A1/A3 gap | 判定 |
|------|---------|---------------------|--------|----------|----------|-----------|------|
| v4-a | 背 government | [94,412][986,765] → [61,379][1019,798] | 357 | [88,820][435,901] | ABSENT（crowded 音标行让位） | **22 / 22** | PASS（A2 N/A；A4 22、A4b 379=357+22 ✓） |
| v4-b（右滑翻正面） | 正 government | 同上 | 357 | [88,820][435,901] | ABSENT | 22 / 22 | PASS |

- crowded 命中证据：背面音标行/「·」缺省（非 crowded 的 v0-1 背有音标）、词头为紧凑字号（高 81px vs 113px）、间距 8dp（22px）而非 24dp（66px）→ 即「顶距 0 分支」仍预留 `bannerInset`，间隙恰 8dp（`CONTENT_GAP_DP`）。
- `db 400|30|1`；`pid=5962`；`fatal=0 anr=0`。
- 偏离：先试 1080×1200（`v4-try1200/`）亦命中 crowded，但内容区仅 259px（档位片文字被压成 10px 高、无词头节点）→ 改用 1080×1400 以取得可读的词头 bounds。

### V5 横屏（2340×1080，393dp 高，DARK）— 正面通过 / 背面 not-run + 观察 — `v5/v5.log`、`v5/v5-flip.log`

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | gap | 判定 |
|------|---------|---------------------|--------|----------|----------|-----|------|
| v5-a / v5-b（同帧） | 正 government | [439,397][1901,750] → [406,364][1934,783] | 342 | [433,849][780,882]（高 **33px**，被裁） | [1329,866][1563,882]（高 **16px**，被裁） | A1 66 / A2 83 | A1/A2/A4 PASS（A4b 364=342+22 ✓） |
| v5-c-afterflip（横幅下方 y=900 左滑翻背面） | 背 government | 同上 | 342 | **ABSENT**（背面内容零高度） | ABSENT | — | **A3 not-run（视口限制）** |

- **观察项（新）**：横屏 + 横幅时 `top = 342 + 463 + 44 = 849`，底部预算 `max(bottomBar,72dp)` → 卡面可用高度仅 **33px**：正面词头/音标被压成细条（截图 `v5-a.png` 可见 government 仅剩上缘）；背面内容完全不显示（无节点，`v5-c-afterflip.png` 仅横幅）；另常驻手势说明「上滑提交 · 轻点选档位 · 左滑翻面 · 右滑开抽屉」[846,750][1588,816] 与横幅外扩底 783 重叠 33px。**未判 T11 失败（不叠字成立），作为布局挤压/浮层互叠观察项报 PM 定夺**（可归 R1-a 候选或 Dev 评估横幅紧凑形态）。
- 翻面：在横幅区域（y=594）左滑无效（滑到横幅上未翻面），在横幅下方（y=900）左滑成功（`v5-flip.log`）。
- `db 400|30|1`；`pid=6229`；`fatal=0 anr=0`。

### V6 浅色 LIGHT 主题（默认屏 1080×2340@440）— 通过 — `v6/v6.log`（DARK 基线由 V0–V5 覆盖）

| 抓样 | 卡面/词 | banner inner → outer | 顶栏底 | wordHead | phonetic | A1/A2 gap | 判定 |
|------|---------|---------------------|--------|----------|----------|-----------|------|
| v6-a | 背 government | [94,467][986,820] → [61,434][1019,853] | 412 | [88,919][435,1000] | [216,1017][450,1083] | 66 / 164 | PASS（A4 22 ✓） |
| v6-b（右滑翻正面） | 正 government | 同上 | 412 | [88,919][659,1049] | [216,1077][485,1143] | 66 / 224 | PASS |

- 主题切换：设置→外观→界面主题→「浅色」→ prefs `theme_mode=LIGHT`（`v6.log`）；截图 `v6-b.png` 目视：浅底深字、横幅底色淡绿、按钮可读，未叠字。测后已切回 `深色`（`v6/theme-restore.log`：`theme_mode=DARK`）。
- `fatal=0 anr=0`。

### V7 出现/消失动画 — 稳定态通过；过渡帧 not-run（帧率不足） — `v7/v7.log`、`v7/enter/scan.txt`、`v7/exit/scan.txt`

- 方法：`screenrecord`（设备端，enter 14s / exit 10s）+ `screencap` 连拍（enter 45 帧 / exit 24 帧）并发；帧分类脚本 `tools/png-anim.cjs`（亮行分段 + `(990,620)` 底色探针：卡片底 `22,21,19` / 横幅底 `37,40,36`）。
- 出现（冷启进入 feed，`am start` host=1797779657612 → burst 完成 1797779705886，45 帧/48.3s ≈ **1.07s/帧**）：
  - frame-01 桌面（bg 15,15,25）→ 02 启动白屏（250,248,243）→ 03–04 载入页「词忆/正在载入词库」（亮行 974–1044、1286–1289）→ 05 **无横幅稳定态**（词头 ink 499–578，即 box top 456）→ 06–45 **横幅完全展开稳定态**（亮行 490–512 / 561–597 / 617–652 / 740–773 / 962–1041 = 「自适应建议」/ 理由 2 行 / 按钮 / 词头；bg 37,40,36；词头 box top 919）。
  - **未捕到 220ms 过渡帧**（帧间隔 ≫ 动画时长）→ 动画过渡帧 **not-run（模拟器连拍帧率不足）**。
- 消失（tap 忽略，host=1797779720368；24 帧 ≈ 1.0s/帧）：frame-01–02 横幅稳定态 → 03–24 **无横幅稳定态**（词头 ink 499–578，box top 456）→ 未捕到 150ms 过渡帧（同上 not-run）。
- 稳定态断言：`v7-after-enter`（正 government）banner inner [94,467][986,820] outer [61,434][1019,853]；A1 66/A2 224 PASS；`v7-after-exit`：banner ABSENT，词头 [88,456][659,586] → **top 456 = baseTop（回落 463px = bannerInset，占位回收）**。
- 录屏证据：`v7/enter/t11r-enter.mp4`（272,955 B）、`v7/exit/t11r-exit.mp4`（86,818 B）已 pull 至工作目录（本机无 ffmpeg，未逐帧抽取；可人工回放）。
- `pid=7127`；`fatal=0 anr=0`。

### V8 采纳 — 通过 — `v8/v8.log`

- 重注夹具（`fixture/reinject.log`：db/prefs sha host=device match；prefs 10/50 DARK；progress|review_log 400|30）。
- v8-1-before（背 system）：banner inner [94,467][986,820] outer [61,434][1019,853]；词头 [88,919][390,1032]；音标 [216,1049][377,1115]；A1 66 / A2 196 PASS；「采纳」中心 (174,755)。
- tap 采纳 → `banner_gone poll=1 elapsed=7684ms`（含 1 次 dump；设置变更触发 `key(vm.generation)` 重建，横幅直接消失）。
- v8-2-after-apply：**banner ABSENT**；词头 [88,456][390,569] → top 456（**baseTop Δ0px**，回落 463px）；音标 [216,586][377,652]；prefs：`daily_review_limit=58`、`daily_new_limit=5`（与 §0 期望一致）；`db 400|30|1`（未提交）；「已按建议调整每日队列」在本帧节点中未捕获（瞬态消息，非断言项）。
- 重启进程（pid 8037，launch 17.3s）：`banner_seen=0`（8 次轮询）；v8-3-relaunch：banner ABSENT；词头 [88,456]；prefs 5/58；`fatal=0 anr=0`（采纳后 days=400/58=6.9≤7 → 引擎不再给建议 ✓）。

### V9 忽略 — 通过 — `v9/v9.log`

- 重注夹具（`fixture/reinject.log` 23:20:38：db/prefs sha match；10/50 DARK；400|30）。
- v9-1-before（背 system）：banner outer [61,434][1019,853]；词头 [88,919][390,1032]；音标 [216,1049][377,1115]；A1 66 / A2 196 PASS；「忽略」中心 (356,755)。
- tap 忽略 → `banner_gone poll=1 elapsed=4026ms`；v9-2-after-dismiss：**banner ABSENT**；词头 [88,456][390,569]（**baseTop Δ0px**）；音标 [216,586][377,652]；prefs **10/50 不变**；同会话再等 3 次 dump `reappear=0`；`db 400|30|1`；`pid=8397`；`fatal=0 anr=0`。
- 重启进程（pid 8686）：`banner_seen poll=1 elapsed=3548ms` → v9-3-relaunch：横幅再次出现（outer [61,434][1019,853]、词头 top 919、A1 66 / A2 196 PASS）、prefs 10/50 → 「忽略仅本会话生效」符合源码语义（`dismissAdaptiveSuggestion` 置内存标记，不落盘），记观察项。

---

## 3. 观察项（非 T11 叠字判定失败；报 PM 定夺）

1. **横屏 + 横幅的布局挤压（新）**：2340×1080（393dp 高）下正面词头/音标被压成 33px/16px 细条、背面内容零高度（无节点）——横幅占位 168dp + 顶栏 126dp + 底部预算使内容区仅 33px；不叠字成立但内容不可读。建议 Dev 评估横屏/矮屏下横幅紧凑化或卡片区可滚动（可转 R1-a 候选 / 技术债）。
2. **短屏 1080×860（313dp）+ 横幅**：卡面内容区 49px、词头被裁出；同态常驻手势说明（bottom 96dp 浮层）覆盖横幅按钮行 → 浮层互叠观察（R1-a 候选）。
3. **横屏常驻手势说明 [846,750][1588,816] 与横幅外扩底 783 重叠 33px**（同上，R1-a 候选）。
4. **1.28.6(83) 浮层覆盖期间无障碍节点树畸变**（「n.」压成 6px、缺「·」/音标节点；点忽略后恢复）——修复后 84 各态节点正常，记录为修复前对照现象。
5. 采纳后瞬态消息「已按建议调整每日队列」未在 ~8s 后节点中捕获（非断言项）。
6. 忽略后重启进程建议再次出现（仅本会话忽略，符合预期语义）。
7. 横幅可视外扩：语义节点 bounds 不含 12dp 内边距，可视底 = 语义底 + 12dp；本报告断言取更严的可视外扩口径，并验证 `outer.top == headerBottom + 8dp`。

**偏离（均 QA 侧）**
- 设置 10/50 首次 UI 点选误中上排选项（`daily_new_limit` 一度=50）；改用按行定位 `tools/t11r-tap-chip.cjs` 后 10/50 正确；仅发生在 83 夹具准备阶段，84 阶段一次成功。
- V0 首次断言调用缺 `.xml` 后缀 → 由已存 XML 用同一脚本回填（`v0-1-initial/2-front/3-other-card.assert.txt`）。
- V1 首次翻面滑点 y=1300 超出 720×1280 屏幕 → 改为按当前屏宽高比例取点后重跑 V1 成功。
- V4 先试 1080×1200（`v4-try1200/` 保留）：crowded 命中但内容区 259px（档位片文字 10px、无词头节点）→ 改 1080×1400。
- V5 翻面在横幅区（y=594）无效，改横幅下方（y=900）成功（`v5/v5-flip.log`）。
- `reinject.sh` 首跑一行 `db_counts` 未定义（仅日志一行空值；db/prefs sha 校验均通过；已修正脚本）。

---

## 4. 收尾与还原

| 步骤 | 结果 | 证据 |
|------|------|------|
| 收尾前 (23:22:47) | uid=0(root)；pid 8686；84/1.28.7；配置：wm 1080×2340 / 440dpi / font_scale 1.0 / accel_rot 1 / user_rot 0 / theme DARK；`/sdcard/t11r-enter.mp4`、`/sdcard/t11r-exit.mp4`、`/sdcard/ui.xml`、`/data/local/tmp/qa_t11r_fixture.db`、`/data/local/tmp/qa_t11r_prefs.xml` 存在；logcat 末 600 行 fatal=0 anr=0 | `wrapup/wrapup.log`、`wrapup/logcat-final-84.txt` |
| 清理 | 删除 `/sdcard/t11r-enter.mp4`、`/sdcard/t11r-exit.mp4`、`/sdcard/ui.xml`、`/data/local/tmp/qa_t11r_fixture.db`、`/data/local/tmp/qa_t11r_prefs.xml`（均 No such file） | `wrapup/wrapup.log` |
| 还原基线 | `sop.sh restore T11-R` 23:23:01：`restorecon_ok`；**`restore verified: 7 files identical`**；`after-restore.sha256` == `base-files.sha256`；`restore-diff.txt` 0 字节；rc=0 | `cmd.log`、`after-restore.sha256`、`restore-diff.txt`、`wrapup/post-restore-rooted.txt` |
| finalize --rooted | force-stop + unroot + 清 `/data/local/tmp/qa_*` + 删 `/sdcard/Download/qa-bad-*.json` + `logcat -c` → `[ok] 收尾完成` | `cmd.log`、`wrapup/wrapup.log` |
| 终态回读 (23:23:16) | `uid=2000(shell)`；pid 空；`versionCode=84 / versionName=1.28.7`；wm 1080×2340 / 440dpi；font_scale 1.0、accel_rot 1、user_rot 0；Download 与动手前一致（22 文件 + `FastMinding/`，无 t11r/qa 残留）；`/data/local/tmp` 无 `qa_*`/t11r 文件；`/sdcard/ui.xml` 不存在 | `wrapup/post-final.txt`、`wrapup/download-before.txt` |

**已删（本轮 QA 创建/推送）**：`/sdcard/t11r-enter.mp4`、`/sdcard/t11r-exit.mp4`、`/sdcard/ui.xml`、`/data/local/tmp/qa_t11r_fixture.db`、`/data/local/tmp/qa_t11r_prefs.xml`；app 数据（夹具 DB、prefs 10/50、主题切换等）由 `base.tar` 整体还原 7/7 逐字节一致；logcat 缓冲已清空。
**保留（未动）**：`/sdcard/Download` 既有 22 文件 + `FastMinding/` 目录（ciyi-backup-*.json ×12、ciyi-fixture.apkg、ciyi-gz-test.json.gz、ciyi-my-words-20261114-0728.csv、ciyi-pack-fixture-20261114-1623.zip、ciyi115-restore-point.json.gz、ciyi115-tampered.json、ciyi_template.csv、fixture-pack.zip、sense78.json、test-import.csv、FastMinding/）；`/data/local/tmp` 既有 ciyi-*/fixture.db/quiz*/restore.db/v1.db/fm-*.xml/dalvik-cache 等；设备安装 1.28.7(84)、数据=基线快照。

---

## 5. not-run / 残余风险

1. **V3 短屏（1080×860）A1/A2/A3**：词头/音标被裁出布局树（内容区 49px）→ not-run（视口限制），仅有 A4/A5 与截图。
2. **V5 横屏背面 A3**：背面内容零高度无节点 → not-run（视口限制）；正面有 33px/16px 细条读数。
3. **V7 动画过渡帧**：连拍 ~1 帧/秒，远低于 enter 220ms / exit 150ms；未捕到过渡帧（screenrecord mp4 留证但本机无 ffmpeg 未抽帧）→ not-run（模拟器帧率不足）。
4. 真机 D6；分屏/小窗/平板/折叠屏、不同 Android 版本、厂商字体缩放 → not-run。
5. 1.28.7(84) JVM 全量本轮 QA 未重跑（Dev/PM 门禁：JVM 102/1088 0/0/0、Lint 0、`--verify-evidence` pass）。
6. 夹具为「设置 10/50 + DB 注入 400 到期 + 30 条 review_log」构造（非自然学习产生）；建议文案/阈值语义按源码规则 1 镜像核对一致。

---

## 6. 证据索引（`A:\projects\ciyi_qa_work\sim-20261220\T11-R\`）

- 换装/基线：`preflight.txt`（83）、`install.log`、`base.tar`（仓库外）、`base.tar.sha256`、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`、`pre84/preflight.txt`、`snap84/{base.tar,base.tar.sha256,base-files.sha256,base.ls.txt,base.meta,cmd.log}`、`after-restore.sha256`、`restore-diff.txt`
- C0 对照 `control-1286/`：`c0.log`、`c0.png`、`c0.nodes.txt`、`c0-ui.xml`、`c0-ui.assert.txt`、`c0-after-dismiss.{png,nodes.txt,xml,assert.txt}`、`prefs-fixture-1286.xml`、`inject-1286.log`
- 夹具 `fixture/`：`ciyi-fixture.db`（仓库外）、`ciyi-fixture-expect.txt`、`prefs-fixture.xml`、`apply.log`、`inject.log`、`reinject.log`、`push.log`、`ui-settings-84.{xml,nodes.txt,png}`、`db-fixture-ls.txt`、`base-extract/`、`db-before/`
- 矩阵：`v0/{v0.log,v0-explore.log,v0-{1-initial,2-front,3-other-card}.{xml,nodes.txt,assert.txt,png},v0-initial.*}`；`v1/{v1.log,v1-a.*,v1-b.*}`；`v2/{v2.log,v2-a.*,v2-b.*}`；`v3/{v3.log,v3-a.*,v3-b.*}`；`v4/{v4.log,v4-a.*,v4-b.*}`、`v4-try1200/`（首试）；`v5/{v5.log,v5-flip.log,v5-a.*,v5-b.*,v5-c-afterflip.*}`；`v6/{v6.log,theme-restore.log,v6-a.*,v6-b.*}`；`v7/{v7.log,enter/{frame-01..45.png,index.txt,scan.txt,scan.csv,t11r-enter.mp4},exit/{frame-01..24.png,index.txt,scan.txt,scan.csv,t11r-exit.mp4},v7-after-enter.*,v7-after-exit.*}`；`v8/{v8.log,v8-1-before.*,v8-2-after-apply.*,v8-3-relaunch.*}`；`v9/{v9.log,v9-1-before.*,v9-2-after-dismiss.*,v9-3-relaunch.*}`
- 收尾 `wrapup/`：`wrapup.log`、`download-before.txt`、`post-restore-rooted.txt`、`post-final.txt`、`logcat-final-84.txt`
- 截图 40+ 张 png、原始 XML、完整 logcat、录屏 mp4、夹具 DB、base.tar 留工作目录；仓库 `qa/evidence/sim-20261220/T11-R/` 只归档文本摘要 + nodes + assert + `fatal-check.txt` + `result.md`。
- 工装（`sim-20261220/tools/`）：`t11r-lib.sh`、`t11r-run-lib.sh`、`t11r-cfg.sh`、`t11r-variant.sh`、`t11r-assert.cjs`、`t11r-tap-chip.cjs`、`t11r-nodeband.cjs`、`t11r-save.sh`、`t11r-reassert.sh`、`t11r-build-fixture.cjs`、`t11r-inject.sh`、`t11r-reinject.sh`、`t11r-fixture-apply.sh`、`t11r-c0.sh`、`t11r-c0-note.sh`、`t11r-c0-assert.sh`、`t11r-v0.sh`、`t11r-v0-explore.sh`、`t11r-v0-assert-backfill.sh`、`t11r-v5-flip.sh`、`t11r-v6.sh`、`t11r-theme-dark.sh`、`t11r-v7.sh`、`t11r-v7-scan.sh`、`t11r-v8-apply.sh`、`t11r-v9-dismiss.sh`、`t11r-wrapup.sh`、`t11r-install84.sh`、`t11r-pull-anim.sh`、`t11r-waitboot.sh`、`png-anim.cjs`
