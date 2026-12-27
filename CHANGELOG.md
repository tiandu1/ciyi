# 更新日志

## 1.30.0 (93) — 2026-12-28

- **设置页重设计（老板 seq1145/1173 拍板；方案 shared/ciyi-设置页重设计方案-20261227.md v0.1，§7 六项已批）**：
  - **抽屉瘦身**：移除与详情页重复的 8 个设置分组（外观/卡片字段/学习/拼写/每日目标/个人挑战/提醒/发音）；保留「设置」入口（副标题「全部设置 · 搜索 · 恢复默认」）+ 词库 / 学习工具 / 数据操作全部导航与操作入口 + 页脚。
  - **常用设置侧边栏**（抽屉新区）：默认 6 项（界面主题 / 进入时隐藏释义 / 只学核心词 / 主动提醒 / 朗读速度 / 今日达标词数），仅开关与短选两类（短选行 = 标题 + 当前值 + › → 选项弹层）；区头「编辑」进自定义编辑态。
  - **自定义编辑态**：增（白名单简短控件，按分组）/ 删（允许删到空态）/ 上移·下移（▲▼，48dp）/ 恢复默认（二次确认）/ 上限 8（满时禁用添加并显示「侧边栏最多放 8 项。请先移除一项，再添加新的。」）；改动即时自动保存；空态文案「侧边栏还没放设置项。点「编辑」添加常用项，或进「全部设置」。」；不使用拖拽（v1 按方案）。
  - **持久化**：本机 `ciyi_prefs` 键 `drawer_quick_settings`（JSON 有序 id 数组；commit 结果检查失败 Log.w + 提示）；非法/未知/重复 id 过滤、超上限截断、缺失/损坏回退默认 6 项、合法空数组保留空态；**不写入 Settings 快照与 JSON 备份**（本机 UI 个性化，与主题一致）。
  - **详情页**：全部 11 组 62 项不丢（SettingsCatalog id/默认值/搜索/项级+组级恢复默认机制不变），分组显示顺序调整为 外观→卡片字段→学习队列→调度算法→每日目标→个人挑战→拼写练习→本地提醒→发音→备份与换机→统计显示；搜索框/快速配置/备份卡/应用更新卡（置底）/统计入口/页脚保留；搜索无结果与朗读不可用文案按品味 v0.2 改为「问题 + 下一步」。
  - **覆盖**：抽屉宽度响应式（竖屏 min(86% 屏宽, 360dp) / 横屏 300dp / fontScale ≥1.5 全宽）；编辑态横屏居中面板（宽 ≤480dp）；全部可点 ≥48dp；深色/主题色沿用现有 Theme/accentMode；详情页保持单列 LazyColumn（**横屏两栏未实现**，见 not-run）。
- 兼容性：**权限仍 6 项不变（无新增）**；DB 仍 v15、备份 schema 13（MIN=2）、备份设置键数不变（`drawer_quick_settings` 不入备份）；包名 `com.ciyi.app`、SM-2/FSRS-5 排期与评分口径不变；92→93 同专用 release 证书可 `install -r` 覆盖保留数据；versionCode 只增（92→93）；云同步骨架（81706d5）继续休眠不激活。
- 测试：JVM **139 套件 / 1306 用例，0 失败、0 错误、0 跳过**（新增 QuickSettingsPolicyTest 6 + SettingsRedesignWiringTest 4；既有测试契约按搬迁同步）；Lint 0 Error、Kotlin 零警告；门禁 19 项负对照 + verify-evidence 20 项负对照通过。
- 正式产物：[ciyi-1.30.0-93-release-07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc.apk](dist/ciyi-1.30.0-93-release-07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc.apk)（**9,887,986 字节**，SHA-256 `07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc`，非 debuggable、权限 6 项，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 已知问题 / not-run：深色 / 横屏 / 2× 字号真机视觉与操作（抽屉/编辑态/详情页）由 QA 93 验收；详情页横屏两栏未实现（保持单列滚动；抽屉/编辑态已响应式）；拖拽排序不做（v1 用上下移）；云同步暂缓未激活。

## 1.29.2 (92) — 2026-12-27

- **92 a｜更新清单国内可达兜底**：`UpdateEndpoints.LATEST_ENDPOINTS` 新增 gh-pages 镜像 `https://tiandu1.github.io/ciyi/latest.json` 为首选（与 packs 索引同托管；ALLOWED_HOSTS 已含 tiandu1.github.io，**无新权限/无新依赖**），原 `github.com/.../releases/latest/download/latest.json` 与 `releases/download/update-latest/latest.json` 作为回退（三端点均白名单 + `?t=<分钟>` 防缓存 + 重定向逐跳白名单校验）；`DownloadClient.fetchLatest` 在某端点返回坏清单（`UPDATE_MANIFEST_INVALID`）时不再中止整轮检查：该端点不重试同 URL，直接换下一候选端点（gh-pages 坏/5xx/缺失 → github 主源可成功；`UNTRUSTED_URL` 仍立即中止）。发布口径：每次 Release 同步推 gh-pages `latest.json`（镜像若暂为旧合法清单会短暂显示旧结果，发布侧保证同步；镜像缺失/坏/5xx 自动回退 github）。
- **92 b｜更新独立失败文案**：新增 `DownloadFailure.UPDATE_MANIFEST_INVALID`（复用 `UpdateManifestCodec.ERROR_MESSAGE`）→「更新清单无效，请稍后重试」；`fetchLatest/fetchLatestOnce` 解析失败/缺字段/空体/超限/畸形 JSON 全部使用该文案；词库包索引 `INVALID_MANIFEST`（「词库清单无效或已过期，请稍后重试」）不再混用于更新流。
- 兼容性：**权限仍 6 项不变（无新增）**；DB 仍 v15、备份 schema 13（MIN=2）、设置键数不变；包名 `com.ciyi.app`、SM-2/FSRS-5 排期与评分口径不变；91→92 同专用 release 证书可 `install -r` 覆盖保留数据；versionCode 只增（91→92）；云同步骨架（81706d5）随编译休眠不激活（无 manifest/权限改动，云同步暂缓）。
- 测试：JVM **137 套件 / 1296 用例，0 失败、0 错误、0 跳过**；Lint 0 Error、Kotlin 零警告；门禁 19 项负对照 + verify-evidence 20 项负对照通过。
- 正式产物：[ciyi-1.29.2-92-release-269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01.apk](dist/ciyi-1.29.2-92-release-269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01.apk)（**9,871,598 字节**，SHA-256 `269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01`，非 debuggable、权限 6 项，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 已知问题 / not-run：真实公网 latest.json 镜像/回退由 QA 92 验证（A1–A4/B1–B3 已预备）；packs / Release 89–91 资产不变。

## 1.29.1 (91) — 2026-12-26

- **WS6/A 应用内自动更新**：
  - 检查：启动后按 24h 节流静默检查 `latest.json`（`releases/latest/download` → 滚动 tag fallback、`?t=<分钟>` 防缓存、超时/重试/总预算）；设置「应用更新」开关（独立 prefs `ciyi_updates`，不入备份/设置键数不变）——**关闭=零网络**（自动不触发、手动检查置灰/提示）；手动「检查更新」绕过节流；降级保护 `versionCode` 只接受更高且 `> 当前安装版`。
  - 弹窗与下载：新版弹窗（版本号 + changelog ≤4000 字 + 当前版本）；下载 APK（进度/取消，`DownloadClient.downloadApk` 白名单/重定向逐跳/超时重试/sha256/size≤60 MiB）；校验失败/取消 `finally` 删 `.part`（`cacheDir/updates`）；安装前 `UpdateInstallPolicy` 复核（目录/大小/sha/版本/minSdk）。
  - 安装链路：`FileProvider`（authority `${applicationId}.fileprovider`，`update_paths.xml` 仅暴露 `cacheDir/updates/`）+ `REQUEST_INSTALL_PACKAGES` + `ACTION_VIEW` 调系统安装器（不静默安装；同证书由系统校验）；`canRequestPackageInstalls()` 未授权 → 引导 `ACTION_MANAGE_UNKNOWN_APP_SOURCES`，`MainActivity.onResume` 返回续装；`ActivityNotFoundException`/`SecurityException` 捕获提示「无法打开系统安装器」。
  - 缓存清理：启动/下载前清理 `cacheDir/updates` 旧包与 ≤ 当前版本文件，仅保留 pending；`ciyi_updates` 仅存开关/上次尝试/待安装版本。
  - O-90-1 文案统一：删空首页空态按钮「导入自定义词本」统一为「导入词本」（与抽屉/顶栏一致）。
- **F-90-1 免崩修（91 起）**：`UpdateInstaller.canRequestPackageInstalls()` 包 `try/catch`（SecurityException/异常→false）；新增 `hasInstallPermissionDeclared()`/`hasFileProvider()` 与纯路由 `UpdatePolicy.installRoute`（安装权限/provider 缺失 → 不调用系统 API，直接引导「请到 Release 页手动下载新版覆盖安装」）；`continueInstall()` 与 `resumePendingInstall()`（onResume）覆盖该路径；`FileProvider.getUriForFile`/`startActivity` 的 `IllegalArgumentException`/`SecurityException`/`ActivityNotFoundException` 全部捕获免崩。**90 端无安装权限/provider 不在 90 修复（老板裁定不重发 90）；90 用户请手动下载 91 APK 覆盖安装，应用内安装能力自 91 起可用。**
- 兼容性：**权限 6 项（新增 `REQUEST_INSTALL_PACKAGES`；含 `INTERNET`）**；DB 仍 v15、备份 schema 13（MIN=2）、设置键数不变；包名 `com.ciyi.app`、SM-2/FSRS-5 排期与评分口径不变；90→91 同专用 release 证书可 `install -r` 覆盖保留数据；versionCode 只增（90→91）；**90 用户请手动下载 91 APK 覆盖安装：应用内安装能力自 91 起可用（90 无 `REQUEST_INSTALL_PACKAGES`/FileProvider，不在 90 端修，老板裁定不重发 90）**。
- 测试：JVM **133 套件 / 1277 用例，0 失败、0 错误、0 跳过**；Lint 0 Error、Kotlin 零警告；门禁 19 项负对照 + verify-evidence 20 项负对照通过。
- 正式产物：[ciyi-1.29.1-91-release-394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034.apk](dist/ciyi-1.29.1-91-release-394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034.apk)（**9,855,218 字节**，SHA-256 `394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034`，非 debuggable、权限 6 项含 `INTERNET`/`REQUEST_INSTALL_PACKAGES`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 已知问题 / not-run：真实系统安装器界面/未知来源授权/真实公网更新下载与 D-A3 老板真机覆盖安装走查由发布前真机验证覆盖（门禁不跑设备，D-A3 必须走一次）；packs 资产发布仍待批。

## 1.29.0 (90) — 2026-12-26

- **F-89-1 修复（P1，90 首项）**：恢复备份时 `sense_recall_events.source` 保留（`RestoreRunner` INSERT 补 `source` 列，`row.optString("source", RecallSource.AUTO)` 并按 `RecallSource.ALL` 校验、非法回落 `AUTO`）；手动标记回忆的展示/删除入口恢复；新增 `RecallRestoreSourceTest`（MANUAL 原样 / AUTO / 缺省→AUTO / 非法→AUTO，真实 SQLite 先红后绿）。
- **WS5/B 词库包下载与管理**：
  - 资产裁剪：APK 仅内置 CET4（`assets/packs/cet4.tsv` + 只含 cet4 的 manifest）；cet6/ielts/kaoyan 源 TSV 移出 APK 至 `packs-src/`。
  - `tools/build-pack.cjs`（Node 零第三方依赖）：TSV → PackExchange zip（manifest.json + 9 列 TSV）→ `dist/packs/pack-<id>-v<N>.zip` 并更新 `release/packs.json`（cet4 308,212 B / cet6 395,982 B / kaoyan 369,481 B / ielts 365,366 B）；packs 资产发布待批，不在本版发布。
  - seed 账本 `ciyi_packs`（`asset_seed_<code>`）：首装仅导 CET4；85→90 老库同版本只记账本不重导；用户删除后 `NO_REVIVE` 不复活；demo 仅 manifest 不可读+账本空+0 库极端兜底。
  - `WordRepository.installPack`（事务内 `PackInstallStore`）：整包重建 `bank_words` 新顺序，lexicon/progress/标签/卡片夹/个人内容按词保留；新装 `builtin=0`、更新保留原 `builtin` 与名称；旧 SAF 差量合并 `importPack` 不变。
  - `deleteBank` 全库可删（内置/下载/本地/自定义）：`AutoBackup.snapshotV2("before-delete")` 先于写事务 → `PackDeleteStore`（logs `bank_id=-1`、清 `study_resume/bank_words/banks/undo`，共享数据保留）→ 清 `ciyi_prefs` 会话/挂件键（保留 `asset_seed_cet4`）→ 清 `cacheDir/packs` 该包 `.zip/.part`。
  - `PackManagerScreen`（抽屉「词库包管理」入口 + 空态「下载词库」入口）：五态列表（名称/词数/大小/已下载/可更新/可下载/本地/需升级 App）、下载进度+取消、校验（zip 解包 + code/version/词数，失败拒绝不落库）、更新/重新下载/删除确认、刷新与失败重试；一次仅一包；按钮 ≥48dp、低饱和配色、无底栏。
  - D-B2 网络健壮性：清单 `PACK_INDEX_ENDPOINTS` 三端点 fallback、`?t=<分钟>` 防缓存、超时/重试/总预算；主 URL 2 次 + mirrors 各 1 次（≤4 次）；仅白名单主机 HTTPS GET、重定向逐跳校验；仅 `DownloadClient` 一处网络入口。
  - D-B5 临时包清理：下载中 `.part`→校验后 `.zip`→导入 `finally` 即删；失败/取消 finally 删；启动兜底 + 进页/新下载前清 `cacheDir/packs` 孤儿并删空目录。
  - 删空后首页空态「还没有词库」+「下载词库」/「导入自定义词本」；抽屉词库段空提示；抽屉删除按钮对全部词库显示（重命名仍仅非内置）。
- 兼容性：**权限 5 项（新增 `INTERNET`；无 `REQUEST_INSTALL_PACKAGES`，留 91）**；DB 仍 v15、备份 schema 13（MIN=2）、备份设置键数不变；包名 `com.ciyi.app`、SM-2/FSRS-5 排期与评分口径不变；89→90 同专用 release 证书可 `install -r` 覆盖保留数据；versionCode 只增（89→90）；85→90 老内置 cet6/ielts/kaoyan 保留为「本地」可删、可由清单接管更新（整包重建、进度按词保留）。
- 测试：JVM **132 套件 / 1270 用例，0 失败、0 错误、0 跳过**；Lint 0 Error、Kotlin 零警告；门禁 18 项负对照 + verify-evidence 19 项负对照通过。
- 正式产物：[ciyi-1.29.0-90-release-274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e.apk](dist/ciyi-1.29.0-90-release-274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e.apk)（**9,854,762 字节**，SHA-256 `274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e`，非 debuggable、权限 5 项含 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 已知问题 / not-run：真实网络下载/取消/force-stop 中断残留/85→90 覆盖/网络审计由 QA 在 90 出件后验证（已列入 sidecar not-run）；packs 资产发布待批；`REQUEST_INSTALL_PACKAGES` 与 FileProvider 留 91。

## 1.28.12 (89) — 2026-12-25

- **R1-c 单批（含 F-88-1 首项）**：
  - F-88-1：`AdaptiveBannerLayout.TIGHT_FACE_BUDGET_DP` 100→120dp，覆盖 900/760 去横幅后 112.8/105.9dp 临界，正常横屏 132.4dp 与默认竖屏不回归。
  - TD-02 恢复提示裁切：设置页备份卡 `BringIntoViewRequester` + 底部 8dp 留白。
  - TD-03：Reminder cancel/consumeScheduled(2)/post、LocalSettingsStore migrate/read、MainViewModel 设置回滚检查 commit 结果并 Log.w。
  - TD-07 读类 12 处：显式 try/catch（禁 runCatching、CancellationException 先重抛），失败保留上次态并经 message 通道提示（onReadFailed/ReadRefreshMessages）。
  - DF-07 / F-87-1：词条详情/卡片夹/卡片夹词表 `ScreenMessage(vm)`（2.5s 自清），卡片夹归属弹窗内联消息。
  - R1-PERF-02 目标历史日缓存 + 撤销/重置/恢复/删除/批量操作失效；R1-PERF-03 长会话保留当前页前 240 张并同步 Pager；R1-PERF-04 三路径自动快照移出写事务。
  - 文案：TXT-03 hint 指向顶栏搜索并写口径；自定义词库统一「词本」；其它→其他；顶栏/抽屉导入入口统一「导入词本」。
  - A11Y-01 对比度 token 一次定全（正文/次要/辅助/错误/困难/强调对 bg/surface/accentSoft ≥4.5；新增实体 `CiyiDisabled` LIGHT #6B665C / DARK #A29B8C；wcag-contrast v2 168/168 PASS）；A11Y-02 集合词表显式「多选」+onLongClickLabel；A11Y-03 设置卡片字段行/IconTap ≥48dp。
  - TD-05 / UI-04：studyFailed 并入 BottomBar 统一槽位并按实测高度记账，不再与卡背提示重叠。
- 兼容性：DB v15、备份 schema 13、包名 `com.ciyi.app`、权限 4 项（无 INTERNET）、SM-2/FSRS-5 排期与评分口径不变；88→89 同专用 release 证书可 `install -r` 覆盖；versionCode 只增（88→89）。
- 已知问题（F-89-1，P1，既有缺陷）：恢复备份时 `sense_recall_events.source` 未写入（`MANUAL` 回落为 `AUTO`），手动标记回忆的展示/删除入口失效；已于 **1.29.0(90)** 修复（`RestoreRunner` INSERT 补 `source` 并按 `RecallSource.ALL` 校验/非法回落 `AUTO`），89 不热修（Release 说明已披露）。
- 测试：JVM **128 套件 / 1256 用例，0 失败、0 错误、0 跳过**；Lint 0 Error、Kotlin 零警告；门禁 14 项负对照 + verify-evidence 15 项负对照通过。
- 正式产物（F-89-1 修复预备重编，随 90 发布；非 89 重发布）：[ciyi-1.28.12-89-release-2ec3cd4f53530100e345d57eb92d6fc682eca42e187406bdc9272caf744deb6e.apk](dist/ciyi-1.28.12-89-release-2ec3cd4f53530100e345d57eb92d6fc682eca42e187406bdc9272caf744deb6e.apk)（**10,947,018 字节**，SHA-256 `2ec3cd4f53530100e345d57eb92d6fc682eca42e187406bdc9272caf744deb6e`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 发布澄清：已发布 Release v1.28.12-89 的正式件为原 `3eb401836bf634a459888343dda2f228f42a2c16b4453042610c136ecb60dc0b`（127 套件 / 1255 用例，QA 已验，**不重发**）；本仓库 89 文档链接的 `2ec3cd4f…deb6e`（128/1256）为 F-89-1 修复预备重编，随 1.29.0(90) 出件，不属于 89 重发布。

## 1.28.11 (88) — 2026-12-22

- **F-86-1 热修（P1，短屏/极矮视口 + 紧凑横幅：背面正文不可见）**：根因——`wm size 1080×860/900/760` 下宽>高，`WordPage` 的 `landscape = maxWidth > maxHeight` 为 true 走横屏分支；87 的 `tightFace` 带 `!landscape &&` 永不命中，横屏 `BackFace` 固定档位行（Spacer 12dp + chips 48dp）+ 横屏底栏保底 44/72dp + 底部导航栏 48dp 把 `Row(weight(1f))` 正文压成 0（860/760）或 13px（900）。修复：`AdaptiveBannerLayout.TIGHT_FACE_BUDGET_DP` 160→100dp；`isTightFace(viewportHeightDp, topInsetDp, bottomInsetDp, navInsetDp)` 改按真实顶/底占位 + 实测 `WindowInsets.navigationBars` 判定；新增 `COMPACT_CHROME_HEIGHT_DP=360` 与 `shouldCompactChrome(viewportHeightDp)`，FeedPager 在视口高 <360dp 时给 `BottomBar` 传 `compact=true`（内边距 10/6dp、min 16dp，实测约 33dp），卡面底留白随 `onScrimHeightChanged` 自动收敛；`WordPage` 的 `tightFace` 不再排除横屏，命中时 `faceModifier` 底部改用 `bottomBarHeight`（取消横屏 44/72dp 保底）；`BackFace` 在横屏与竖屏的 `tightFace` 分支均将正文（横屏左右分栏 Row / 竖屏 `portraitContent`）、评分档位与短提示收进同一 `OverflowColumn(Modifier.weight(1f), Arrangement.Top, scrollEnabled=interactive)`，首屏可见词头/释义、上滑可滚动到档位；正常横屏 2340×1080（nav 在侧边、可用约 132dp ≥100 → tightFace=false）与默认竖屏布局不变；F-86-2（紧凑横幅单行 ellipsis + 无垂直内边距）保持。
- **测试**：先红后绿/变异——`AdaptiveBannerLayoutTest` 更新/新增（860/900/760 命中 tightFace、2340×1080/默认竖屏/短屏无横幅不命中；`shouldCompactChrome` 边界；紧凑底栏下 860/900/760 背面可用高度 ≥48dp 的几何断言）；`AdaptiveSuggestionBannerWiringTest` 新增 `ultraShortViewportUsesCompactBottomBarToFreeBackFaceSpace` 并更新 `tightShortBackFaceScrollsContentAndGradesTogether`（横/竖两处 tight 分支、实测 nav inset、tightFace 底栏覆盖均含变异对照）；`DesignTokensWiringTest` 更新底留白接线断言。全量 JVM **117 套件 / 1182 用例，0 失败、0 错误、0 跳过**（1.28.10 基线 117/1180，本次 +2 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.11 (88)。
- **正式产物**：`dist/ciyi-1.28.11-88-release-3d482b5a1cf7815af2e2d8b7652c31f26107077d0885f00797e0a5cc47f6a67c.apk`（**10,881,478 字节**，SHA-256 `3d482b5a1cf7815af2e2d8b7652c31f26107077d0885f00797e0a5cc47f6a67c`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）；本轮唯一离线门禁（1.28.11 (88)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 9m 28s），JVM 117 套件 / 1182 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.10(87) 正式产物 `dist/ciyi-1.28.10-87-release-758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced.apk`（**10,881,478 字节**，SHA-256 `758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced`）保留为历史证据。
- **not-run**：QA 88 复验（1080×860/900/760 + 紧凑横幅背面首屏词头/释义可见、上滑可滚达档位；横屏 2340×1080/默认竖屏回归；87→88 同证书 `install -r` 覆盖）待 QA 执行；87 的 TD-07 持锁注入/BM 复跑归 87 报告不受影响。

## 1.28.10 (87) — 2026-12-22

- **TD-07 写/事务类 12 处协程守卫**：新增 `ui/WriteActionGuard.kt`（`WriteGuardMessages` 文案常量 + `guardWriteAction<T : Any>`：显式 `try/catch`、禁用 `runCatching`、`CancellationException` 先重抛、其它异常只回报失败并返回 null）。`MainViewModel` 12 处写操作接入：`restartBank`（clearStudy）、`markSenseRecalled`、`deleteManualRecall`、`addWordTag`、`removeWordTag`、`createFolder`、`renameFolder`、`setDefaultFolder`、`deleteFolder`、`addToFolder`、`removeFromFolder`、`renameBank`。失败统一走 `onWriteFailed(operation, e, failureMessage)`（`Log.w(TAG, …)` + 既有 `message` 通道），保留上次内存态且**仅在成功分支更新状态/提示成功**（`restartBank` 不清理书签/不 selectBank、`markSenseRecalled`/`deleteManualRecall`/`createFolder`/`renameFolder`/`setDefaultFolder`/`deleteFolder`/`addToFolder`/`removeFromFolder`/`renameBank` 成功提示均受守卫结果约束；`addWordTag` 仅 `added == false` 提示已存在，失败显示失败文案）。协程外行为、返回与业务判定语义不变。
- **R1-PERF-01 多义项评分主线程写库修复**：`persistStudy` 中 `events.forEach` 的多义项记录由主线程同步调用改为 `withContext(Dispatchers.IO) { repo.recordSenseRecalls(recalls) }`（先按原顺序构造 `recalls`，IO 内写库；失败沿用既有 `persistStudy` catch：`failedSessions` + `message` + `rebuildFeed(persistInitial = false)`），`saveStudy` 与 `recordSenseRecalls` 顺序与 `gen` 检查不变。
- **F-86-1（86 退修，R1-UI-02 残留）短屏+横幅背面无正文**：`AdaptiveBannerLayout` 新增 `TIGHT_FACE_BUDGET_DP=160`、`NAV_INSET_CONSERVATIVE_DP=48` 与 `isTightFace(viewportH, headerH, bottomBarH, bannerInset)`；`WordPage` 非横屏且极矮时 `BackFace(tightFace=true)` 将背面正文（`portraitContent`）、评分档位与短提示收进同一 `OverflowColumn(weight(1f), Arrangement.Top, scrollEnabled=interactive)`，去掉固定档位行对正文区的挤压（首屏可见词头/释义并可上滑滚动到档位）。
- **F-86-2（86 退修）短屏紧凑横幅说明裁半行**：紧凑单行横幅说明改为 `maxLines = 1` + `TextOverflow.Ellipsis`（语义 `contentDescription` 仍带完整句），并移除 Row 的 `vertical = 6.dp` 内边距（整行高度由 48dp 触控按钮兜底）；短屏上限 `maxSlotHeight(313,78.5,66)=72.5dp` 下占位 64dp 不再被钳位裁切。
- **测试**：先红后绿——新增 `WriteActionGuardTest`(7)（`guardWriteAction` 成功/异常/取消重抛行为 3 例 + 12 处接线/成功分支/文案常量源码断言与变异 + `persistStudy` IO 接线与变异；实现前定向实跑编译红，见交付日志）；`AdaptiveBannerLayoutTest` 新增 2 例（`isTightFace` 短屏判定、紧凑单行 slot 64dp ≤ 上限 72.5dp 与旧 60dp 被裁旧动因）；`AdaptiveSuggestionBannerWiringTest` 新增 2 例（紧凑说明单行 ellipsis 变异、`tightFace` 背面单滚动列接线与变异）。全量 JVM **117 套件 / 1180 用例，0 失败、0 错误、0 跳过**（1.28.9 基线 116/1169，本次 +1 套件 / +11 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.10 (87)。
- **正式产物**：`dist/ciyi-1.28.10-87-release-758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced.apk`（**10,881,478 字节**，SHA-256 `758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）；本轮唯一离线门禁（1.28.10 (87)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 8m 25s），JVM 117 套件 / 1180 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.9(86) 正式产物 `dist/ciyi-1.28.9-86-release-f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56.apk`（**10,881,478 字节**，SHA-256 `f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56`，专用 release 证书首版）保留为历史证据。
- **not-run**：QA 87 复验（TD-07 写类持锁注入抽验/全量冒烟 + PERF-01 BM 同环境复跑对比 85 基线 + F-86-1/F-86-2 短屏收口；86→87 同证书 `install -r` 覆盖与数据保留）待 QA 执行；真机 D6/NR-10 等其余 not-run 沿用前版 sidecar。

## 1.28.9 (86) — 2026-12-22

- **R1-b 批①：TD-01 + R1-UI-06 拼写键盘改造（SpellKeypad/SpellKeyboard）**：固定标准 QWERTY 三行 10/9/7（删除按屏宽 `rows(keysPerRow)` chunk 重排与横向滚动）；键宽按屏宽自适应、宽屏/平板限宽约 600dp 居中、行高 ≥48dp（`SpellKey` heightIn min `touchTarget`）；退格移至第 3 行右侧，底行保留连字符/空格/检查三键；`SpellKeyboard.accepts` 增加单引号 `'`、弯引号 `’` 与句点 `.`，`SpellCheck.normalize` 把 `’`（U+2019）/`‘`（U+2018）归一到 ASCII 单引号（内置四个词库无撇号/句点词条，主要服务自定义/导入词与系统键盘输入；o'clock / o’clock / Mr. 判定正确）；`SpellKeypad` 移出滚动 Column 成为固定底部槽（`Box.align(BottomCenter)+navigationBarsPadding`），内容列末尾留出 `keypadHeight + remainingSafeBottom`，`bottomReserved`/`contentMinHeight`/`pickupBottom` 统一按底部预算记账，9+ 字符两行态不再下推键盘（TD-01）。`spellShowLength`/`cap` 语义、自动前进/重试/提示条与评分/SM-2/FSRS-5 口径不变。
- **R1-b 批①：R1-UI-01/02/03 横幅与手势说明统一让位（AdaptiveBannerLayout/FeedScreen）**：`AdaptiveBannerLayout` 新增 `COMPACT_VIEWPORT_HEIGHT_DP=480`、`MIN_CARD_CONTENT_DP=96`、`shouldUseCompact(width,height)`（横屏或视口高 <480dp）、`maxSlotHeight(viewportH,headerH,bottomBarH)` 与 `slotHeight(..., maxSlotDp)` 上限；FeedPager 按 `boxSize`/顶栏/底栏实测计算紧凑态与占位上限，矮视口/横屏渲染紧凑单行横幅（说明最多 2 行省略 + 采纳/忽略 ≥48dp），可见容器高度与占位同步钳位，横幅可见时去掉 16dp 顶留白；横屏背面内容 Row 去掉固定 `heightIn(min=120.dp)`（weight 吃剩余高度、OverflowColumn 内滚动），避免紧凑占位后把档位行挤出卡面；常驻手势说明在 `bannerActive`/短视口/横屏时让位（`!bannerActive && !shortViewport && !landscape`）。采纳/忽略语义与建议触发口径未变。
- **首个专用 release 证书签名版本（老板 seq717/721，D-A4）**：自 1.28.9(86) 起 release 使用专用 release 证书（仓库外 keystore，PKCS12/RSA 2048/10950 天，alias `ciyi_release`，证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）；`app/build.gradle.kts` 从 `local.properties` 的 `ciyi.release.*` 或环境变量 `CIYI_RELEASE_*` 读取，缺失时 release 构建显式失败、不回退 debug；`benchmark` 变体维持 debug 签名；门禁 `verifySigner` 核对专用 release keystore（sidecar `matchesReleaseKeystore=true`，兼容旧 sidecar）。**85→86 因签名不同无法覆盖安装，需先导出完整备份→卸载旧包→安装 86→从备份恢复。** keystore/密码不入库，离线保管人 Friday/老板；元数据见 `docs/项目交接文档.md` §3。
- **测试**：先红后绿——新增 `SpellKeyboardLayoutWiringTest`(4)（固定三行无 chunk/横滚、600dp 限宽、行高 48dp 标签不换行、退格第 3 行右与底行三键、键盘移出滚动列固定底部槽+底部留白+底部记账，均含源码变异对照）与 `AdaptiveBannerLayoutTest` 新增 3 例（短屏/横屏紧凑判定、占位上限保底、slotHeight 上限）；`AdaptiveSuggestionBannerWiringTest` 更新 T11 契约并新增紧凑/上限/手势说明让位断言与变异；`DesignTokensWiringTest` 同步键盘/安全区/拥挤态/横幅顶留白断言；`SpellKeyboardTest`、`SpellCellsTest`、`SpellCheckTest` 更新为新字符/固定行/弯引号归一契约（修复前定向实跑 3 失败转绿）。全量 JVM **116 套件 / 1169 用例，0 失败、0 错误、0 跳过**（1.28.8 基线 115/1158，本次 +1 套件 / +11 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.9 (86)。
- **正式产物**：`dist/ciyi-1.28.9-86-release-f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56.apk`（**10,881,478 字节**，SHA-256 `f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）；本轮唯一离线门禁（1.28.9 (86)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 7m 13s），JVM 116 套件 / 1169 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.8(85) 正式产物 `dist/ciyi-1.28.8-85-release-3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b.apk`（**10,865,094 字节**，SHA-256 `3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b`，debug 证书签名历史件）保留为历史证据。
- **not-run**：模拟器 86 复验（QA 预案：键盘 360/392dp、横屏、宽屏、2.08× 字号、长词/空格/连字符/撇号/句点词、TD-01 两行态、R1-UI-01/02/03 让位矩阵、85→86 卸载重装+基线注入、新证书指纹/APK sha 核对）待 QA 执行；真机 D6/NR-10 等其余 not-run 沿用前版 sidecar。

## 1.28.8 (85) — 2026-12-21

- **DF-06（P0，QA R1-a 崩溃留证）协程 DB 锁失败未捕获崩溃修复**：新增 `ui/ProgressRefreshGuard.kt`（`guardProgressRefresh` + `ProgressRefreshMessages`）：显式 `try/catch`（禁用 `runCatching`），`CancellationException` 先重抛，其它异常只回报失败、不应用新值。`refreshDailyProgress`（`computeGoalView`/`applyGoalView` 路径）、`addMakeup`、`removeMakeup` 三处 `computeGoalView` 协程统一走守卫：DB 写锁（`SQLITE_BUSY` / `SQLiteDatabaseLockedException`）或其它异常时保留上次 `dailyProgress / compensation / challenge / achievements / challengeCongrats` 不变，经既有 `message` 通道提示「进度刷新失败，已保留上次结果，可重试」（补签文案：「补签未完成，已保留上次结果，可重试」/「取消补签未完成，已保留上次结果，可重试」）并 `Log.w("CiyiGoal", …)`。`WordRepository.refreshAchievements` 的 `beginTransaction`/事务/成就判定语义未改，锁失败由调用侧降级沿用上次 achievements（不改非独占读路径）。同模式扫描清单见交付说明（其余未捕获点本单只登记、不扩大改动）。
- **T12（老板 seq 502 真机反馈）刷卡页提交后底部 UndoBar 与「已记录XX」提交反馈移除**：`FeedScreen` 删除 `vm.undoEvent` 消费块（`undoVisible` + 5s `LaunchedEffect(undo?.seq)` + `vm.dismissUndo()`）与 `UndoBar` 组件（含未用 `Role` import，零警告）；`MainViewModel` 评分路径 `persistStudy` 不再设置「已记录专项练习…」/「已更正原记录…」/「已记录${gradeLabel}」三类 `message`，并清理已无消费点的 `undoEvent` / `UndoEvent` / `undoSeq` / `dismissUndo()` 状态与赋值。保留：评分撤销栈与 `undoCount`/`undoError`/`undoLastMark()`/`discardLatestUndo()`（抽屉「撤销上一次标记 / 还有 N 步可撤销 / 放弃这条撤销」入口不变）、改判回档重算与 `syncRepeat`/义项回忆、集合页 `BatchUndoBar`、`studyFailed` 失败通道及全部非提交类 `message` 通道。
- **测试**：先红后绿——新增 `ProgressRefreshGuardTest`(4)（`JdbcJournalDatabase` 注入 `SQLITE_BUSY` 等价失败：成功应用/锁失败保留旧值+提示/取消重抛；MainViewModel 三处接线与守卫源码含变异对照）与 `SubmitFeedbackRemovalWiringTest`(4)（FeedScreen 无 UndoBar/undoVisible/delay(5000)；persistStudy 无三类 message 与 undoEvent；抽屉撤销与 BatchUndoBar 不变；非提交 message/studyFailed 通道保留，含变异对照）；`DesignTokensWiringTest.undoBarUsesThemeSafeInverseContentColors` 随 UndoBar 退役改为 `submitFeedbackUndoBarIsRetiredFromFeed`。DF-06 红（缺新符号编译红）→绿；T12 红 2/4 失败→绿；两处生产临时变异均 2/4 红后恢复绿。全量 JVM **115 套件 / 1158 用例，0 失败、0 错误、0 跳过**（1.28.7 基线 102/1088；中间 T9 +11/+62、DF-06 +1/+4、T12 +1/+4）；`AchievementWallWiringTest` 版本断言同步 1.28.8 (85)。
- **正式产物**：`dist/ciyi-1.28.8-85-release-3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b.apk`（**10,865,094 字节**，SHA-256 `3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.8 (85)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 10m 35s），JVM 115 套件 / 1158 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.7(84) 正式产物 `dist/ciyi-1.28.7-84-release-24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf.apk`（**10,865,094 字节**，SHA-256 `24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf`）保留为历史证据。
- **not-run**：DF-06 设备端持锁注入复验（2/2 不崩+降级保留旧值/提示+锁释放恢复）与 T12 提交后 t+1/3/5s 无 UndoBar/无提交反馈 + 抽屉撤销可用、集合批量撤销条仍在（QA 在 1.28.8(85) 复验）；其余 not-run 项沿用前版（sidecar 10 项不变）。

## 1.28.7 (84) — 2026-12-20

- **T11（老板 seq 388 真机反馈）自适应建议横幅遮挡首卡文字修复**：`FeedPager` 不再把 `AdaptiveSuggestionBanner` 以 `Box` 纯浮层（`align(TopCenter)` + `padding(top = headerHeight + 8.dp)`）压在 `VerticalPager` 上。新增 `core/AdaptiveBannerLayout`（`TOP_GAP_DP = 8f`、`CONTENT_GAP_DP = 8f`、`slotHeight(横幅高度, active)`：隐藏且高度 ≤ 0 返回 0，否则高度钳制 ≥ 0 后加上下间隙）。横幅容器用 `wrapContentHeight(unbounded = true, align = Top)` 实测自然高度，经 `onSizeChanged` 回传 `bannerContentHeight`；`animateDpAsState` 得到 `animatedBannerHeight` 同时作为容器可见高度（外层 `height(animatedBannerHeight)` + `clipToBounds()`）与 `WordPage` 顶距增量 `bannerInset = AdaptiveBannerLayout.slotHeight(animatedBannerHeight.value, bannerActive).dp`（同一变量逐帧同步）：出现先预占上下间隙再展开淡入（`bannerAlpha`），消失先收位再移除，采纳/忽略后 `bannerInset` 归零、卡片回到原顶距。`WordPage` 新增 `bannerInset: Dp`：正面/背面共用面版顶距 `top = headerHeight + bannerInset + if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg`（短屏/拥挤分支同样预留），竖屏与横屏拥挤态预算改为 `maxHeight - headerHeight - bottomBarHeight - bannerInset`。建议文案（标题/理由/采纳/忽略）、触发阈值与 `applyAdaptiveSuggestion` / `dismissAdaptiveSuggestion` 语义未改。
- **测试**：先红后绿——新增 `AdaptiveSuggestionBannerWiringTest`(5)（实测回传/顶距槽位、拥挤预算与短屏预留、容器裁剪与动画同源、非纯浮层、采纳/忽略语义不变，含变异对照）与 `AdaptiveBannerLayoutTest`(4)；同步 `DesignTokensWiringTest` 既有契约（拥挤预算含 `bannerInset`、面版顶距含 `bannerInset`、预算变异对照）。修复前定向实跑 37 用例 5 失败（red 日志），修复后全绿。全量 JVM **102 套件 / 1088 用例，0 失败、0 错误、0 跳过**（1.28.6 基线 100/1079，本次 +2 套件 / +9 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.7 (84)。
- **正式产物**：`dist/ciyi-1.28.7-84-release-24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf.apk`（**10,865,094 字节**，SHA-256 `24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.7 (84)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 9m 9s），JVM 102 套件 / 1088 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.6(83) 正式产物 `dist/ciyi-1.28.6-83-release-8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e.apk`（**10,865,094 字节**，SHA-256 `8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e`）保留为历史证据。
- **not-run**：真机/模拟器 8 场景实测与截图（QA T11-R：正/背/短屏/小屏/大字体/横屏/dark/出现/消失/采纳/忽略，断言横幅 bottom ≤ 卡片文字 top）；其余 not-run 项沿用前版（sidecar 10 项不变）。

## 1.28.6 (83) — 2026-12-20

- **T8-1（O-2）恢复成功反馈在设置页可见**：`MainViewModel` 新增持久状态 `restoreSuccess`；`finishCommittedRestore` 成功路径把恢复摘要抽为 `val summary = buildString { … }`，同时写入 `message = summary` 与 `restoreSuccess = summary`（同源文案「已恢复：新增 N 词 · M 条进度…」）；`cancelRestore` / `pickRestore` / `confirmRestore` / `retryRestoreSync` 开始或取消时清除。`SettingsScreen` 的 `SettingsBackupCard` 新增 `restoreSuccess: String?` 参数与成功提示槽（位于 `restoreError` 下方，`CiyiAccent` 12sp，持久显示，不受首页底栏 2 秒 `message` 清理影响）；恢复流程语义不变。
- **T8-2（O-3）连续选坏样本不再残留上一条错误**：`pickRestore` 在 `viewModelScope.launch` 起始、进入 `withContext(Dispatchers.IO)` 后台解析前即清 `restoreError = null`（并清 `restoreSuccess = null`）；解析失败后仍写入新原因（`restoreError = reason` + `message = reason`），解析成功预览对话框行为不变。
- **T8-3（O-1）`Reminder.scheduleAt` 检查 `commit()` 返回值**：持久化结果赋给 `persisted`，为 false 时 `Log.w(TAG, …)` 并提前返回，不调用 `alarm.setWindow`（内存态与磁盘一致，由下次 `ensure` 自愈）；成功路径持久化与闹钟参数不变。全仓其它忽略 `commit()` 返回值的调用点只登记清单放入交付说明（本版不改动）。
- **T8-4 `BoundedOutput.toByteArray` 2× 拷贝**：评估后记录不修——`read()` 需要连续 `ByteArray` 交给 `String(bytes)` / 解码与 SHA-256，峰值约为展开大小 2×（≤128 MiB 上限下 ≤256 MiB）；改为分块接口需改动 `BackupReading.read` 对外返回结构，收益有限、风险大于收益，留待后续按需改造。
- **文档治理 WS4-4.3**：`docs/下一步开发提示词-v1.1.md` 顶部标注「已作废，仅约束节有效」。
- **测试**：先红后绿——新增 `RestoreSuccessFeedbackWiringTest`(7) 与 `ReminderScheduleWriteGuardTest`(2)，并同步 `RestoreFailureFeedbackWiringTest` 备份卡接线正则；修复前定向实跑 14 用例 8 失败（red 日志），修复后全绿。全量 JVM **100 套件 / 1079 用例，0 失败、0 错误、0 跳过**（1.28.5 基线 98/1070，本次 +2 套件 / +9 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.6 (83)。
- **正式产物**：`dist/ciyi-1.28.6-83-release-8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e.apk`（**10,865,094 字节**，SHA-256 `8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.6 (83)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 12m 36s），JVM 100 套件 / 1079 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.5(82) 正式产物 `dist/ciyi-1.28.5-82-release-36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf.apk`（**10,865,094 字节**，SHA-256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf`）保留为历史证据。
- **not-run**：恢复成功提示与连续坏样本残留的模拟器/真机端到端（QA 在 1.28.6(83) 定向复验 NR-RV-83）；NR-05 commit 探针复验；其余 not-run 项沿用前版（sidecar 10 项不变）。

## 1.28.5 (82) — 2026-12-20

- **DF-05 提醒排程夏令时墙钟偏移修复**：`ReminderSchedule` 新增 `zoneOffsetAt: (Long) -> Long` 重载（`nextOccurrence` / `nextTriggerAt` / `dueOccurrences` / `deliverableOccurrences` / `snoozeAt`），候选时刻按「候选时刻所在时区的实际 offset」解析（`instantOfLocal` 三探针 0/−24h/+12h：有有效解取较早 → 秋拨重叠取第一次；无有效解取较晚 → 春跳跳空 02:30 顺延 03:30 EDT）；静音判断用 `zoneOffsetAt(candidate)`，`deliverableOccurrences` 内 `canDeliver` 仍传 offset-at-now；固定 offset 旧重载签名与语义逐位保留（委托常量 offset）。`Reminder.ensure` / `snooze` / `deliverScheduled` 改用 `TimeZone.getDefault()` 的 offset-at lambda（春跳前夜排程落在切换日 20:30 EDT、秋拨前夜落在切换日 20:30 EST），`deliverSnoozed` 保持 offset-at-now；免打扰窗口、递送窗口、dailyLimit、snooze 口径不变，不改排期算法与评分口径；权限集合不变且无 `INTERNET`，DB v15 / 备份 schema 13 不变。
- **测试**：`ReminderPlanTest` 13→23 例（新增 America/New_York 2027 春跳（03-14 02:00 EST→03:00 EDT）/秋拨（11-07 02:00 EDT→01:00 EST）回归 10 例：春跳前夜→20:30 EDT、秋拨前夜→20:30 EST、切换后重排不变、多规则 nextTriggerAt、切换日递送同源、秋拨重叠取较早、春跳跳空顺延 03:30 EDT、静音用候选 offset、snooze 跨秋拨落 08:00 EST、固定 −5h 旧重载语义不变）；先红（scratch 复现 got 1805074200000 / 1825633800000 与 QA NR-08 一致 + 新用例编译红 18 errors）后绿；全量 JVM **98 套件 / 1070 用例，0 失败、0 错误、0 跳过**（1.28.4 基线 98/1060，本次 +10 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.5 (82)。
- **正式产物**：`dist/ciyi-1.28.5-82-release-36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf.apk`（**10,865,094 字节**，SHA-256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.5 (82)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 11m 43s），JVM 98 套件 / 1070 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。上一版 1.28.4(81) 正式产物 `dist/ciyi-1.28.4-81-release-04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc.apk`（**10,865,094 字节**，SHA-256 `04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc`）及更早产物保留为历史证据。
- **not-run**：夏令时真实设备端到端注入与提醒自然到点（QA 在 1.28.5(82) 定向复验 NR-08）；其余 not-run 项沿用前版（sidecar 10 项不变）。

## 1.28.4 (81) — 2026-12-20

- **DF-03 超大备份读取 OOM 崩溃修复**：`BackupReading.read` 新增 `declaredSize: Long? = null` 可选参数；2 字节 gzip 嗅探后先做声明大小预检（gzip 对 64 MB 源上限、非 gzip 对 128 MB 展开上限），超限立即抛 `TooLarge` 不再读入大块内容。`LimitedStream` 对非 gzip 源改用 128 MB 展开上限（原 `Long.MAX_VALUE` 无界）；以 1 MiB 分块累加器 `BoundedOutput`（写入前判限）替代 `ByteArrayOutputStream`，消除 64→128 MiB 容量翻倍造成的瞬时双倍占用（gzip 路径同批受益）；`TooLarge` 保持 `Exception` 子类透传，不以 catch `OutOfMemoryError` 兜底。`MAX_EXPANDED_BYTES=128 MiB` / `MAX_SOURCE_BYTES=64 MiB` 阈值与「备份内容超过 128 MB，已拒绝读取」/「备份文件超过 64 MB，已拒绝读取」文案不变。
- **DF-04 设置页恢复失败可见提示**：`MainViewModel.declaredFileSize(uri)` 依次读取 `OpenableColumns.SIZE` 与 `openAssetFileDescriptor().length`（未知则回退流上有界读取）；`pickRestore` 传入声明大小，失败时写入持久 `restoreError`（同时保留 `message`），成功仍清空并弹恢复预览；`SettingsScreen` 的 `SettingsBackupCard` 新增 `restoreError` 参数，在备份按钮下方以 `CiyiWarn` 12sp 持久显示拒绝原因（不受首页底栏 2 秒 `message` 清理影响）。`readAndParse` / `pickPack` 流程与文案不变（自动继承有界读取）。
- **测试**：`BackupReadingTest` 由 13 例扩至 21 例（声明大小预检非 gzip/gzip、精确边界、1 字节超限、非 gzip 超限流有界不读完、跨 1 MiB 块 plain/gzip 完整、多块 gzip 炸弹）；新增 `RestoreFailureFeedbackWiringTest`(5)（pickRestore 传参/持久错误/声明大小回退/设置页渲染/2 秒定时器不清理，含变异对照）；修复前新增 DF-03 用例编译红（缺 `declaredSize` 参数）、DF-04 接线 4/5 断言红，修复后全绿。全量 JVM **98 套件 / 1060 用例，0 失败、0 错误、0 跳过**（1.28.3 基线 95/1014，含 T4 迁移链 +2 套件 / +33 用例与本次 +13 用例）；`AchievementWallWiringTest` 版本断言同步 1.28.4 (81)。
- **正式产物**：`dist/ciyi-1.28.4-81-release-04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc.apk`（**10,865,094 字节**，SHA-256 `04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.4 (81)）3 项核心任务实际执行（78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 12m 26s），JVM 98 套件 / 1060 用例全绿、Lint 0 Error、Kotlin 零警告、14 项负对照通过。
- **not-run**：真机/模拟器 130 MiB 样本端到端与设置页错误可见性截图（QA 在 1.28.4(81) 复验 NR-06）；其余 not-run 项沿用前版。

## 1.28.3 (80) — 2026-12-20

- **DF-01 自动快照补传 `word_tags`**：`AutoBackup.snapshotV2` 与手动导出共用抽取出的 `internal fun v2Payload(dump, settings, exportedAt, kind)`，`BackupCodec.build` 补传 `wordTags = dump("word_tags")`；自动快照载荷现与 `exportJson` 携带同一套 schema-13 的 17 张表（此前漏 `word_tags`，自动快照静默丢词级标签）。`snapshotV2` 的开关判断、算法读取与写盘行为不变；`beforeMigration` 属 schemaVersion=1 旧格式快照，不属本次范围（记录不修）。
- **DF-02 破坏性操作统一清空两类撤销凭据**：新增 `BatchEditStore.clearSlot()`（事务内删 `learning_meta` 的 `last_batch_undo`，`undoLast` 复用）与顶层 `internal fun clearUndoHistory(db)`（清 `undo_stack` + 批量槽）；`WordRepository.restore` / `resetBankProgress` / `deleteBank` 三处原 `undo(db).clear()` 统一改调 `clearUndoHistory(AndroidJournalDatabase(db))`，恢复 / 重置 / 删除后不再残留可误作用的批量单步撤销槽。
- **UI 行为改动（3 行）**：`MainViewModel.synchronizeRestoredUi` / `deleteBank` / `resetCurrentBank` 成功路径各补 `batchUndoHint = null`，与 DB 清槽同步，避免清槽后仍显示批量撤销提示；其余 UI 与流程不变。`openSmartCollection` 在 restore 后未重置仅记录不修。
- **测试**：新增 `BackupSnapshotFidelityTest`(3) 与 `UndoSlotClearingTest`(5)；修复前实跑 8 用例中 5 红（缺 `word_tags` / 批量槽未清 / ViewModel 未置空），修复后全绿；全量 JVM **95 套件 / 1014 用例，0 失败、0 错误、0 跳过**；`AchievementWallWiringTest` 版本断言同步 1.28.3 (80)。
- **正式产物**：`dist/ciyi-1.28.3-80-release-d592e71edc729c6c70611f0d5357ef12bde1646feca3a6091f9d7ea1db90de8e.apk`（**10,865,094 字节**，SHA-256 `d592e71edc729c6c70611f0d5357ef12bde1646feca3a6091f9d7ea1db90de8e`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.3 (80)）3 项核心任务实际执行（78 actionable tasks: 78 executed），JVM 95 套件 / 1014 用例全绿、Lint 0 Error、14 项负对照通过；not-run 10 条保留。

## 1.28.2 (79) — 2026-12-20

- **Lint 机械清理 — Compose 状态自动装箱（AutoboxingStateCreation 20 → 0）**：按 `:app:lintRelease` 报告，8 个文件 20 处 `mutableStateOf(0/0L/0f/…)` 换成 `mutableIntStateOf` / `mutableLongStateOf` / `mutableFloatStateOf`（含 import）：`CiyiWidgetConfigureActivity`(1·Long)、`ExtrasScreens`(1·Int)、`FeedScreen`(2·Int/Long)、`MainViewModel`(12·Float/Long/Int)、`RecallQuizScreen`(1·Long)、`SettingsReminderControls`(1·Float)、`SettingsScreen`(1·Float)、`SettingsSetupScreen`(1·Int)。只改状态持有方式，不改 UI 结构、文案、算法与阈值；重跑 `:app:lintRelease` 该类归 0、0 Error。
- **测试**：全量 JVM **93 套件 / 1006 用例，0 失败、0 错误、0 跳过**（未新增/删除用例，计数与 1.28.1 一致）；`AchievementWallWiringTest` 版本断言同步 1.28.2 (79)。
- **正式产物**：`dist/ciyi-1.28.2-79-release-db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97.apk`（**10,865,090 字节**，SHA-256 `db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97`，非 debuggable、无 `INTERNET`）；本轮唯一离线门禁（1.28.2 (79)）3 项核心任务实际执行（78 actionable tasks: 78 executed），JVM 93 套件 / 1006 用例全绿、Lint 0 Error、14 项负对照通过；not-run 10 条保留。

## 1.28.1 (78) — 2026-12-07

- **词库组织、质量与性能阶段**：在 1.22–1.27（设置自由度与本地提醒、徽章成就、界面设计系统、语境化学习、建议式自适应队列、多模态主动回忆）基础上完成词库组织收口。数据库升至 v15、备份 schema 升至 13；无新增权限（仅此前 1.27 的 `RECORD_AUDIO`）、无 `INTERNET`；不改 SM2/FSRS 排期算法与评分口径。
- **1.28.1 词级标签**：新表 `word_tags(lexicon_id,tag)`（复合主键去重、`CHECK(trim 非空)`、`idx_word_tags_tag`），词详情页「标签」区可增删；备份 schema 13 全接线（导出/校验/REPLACE 删除/恢复重映射），≤v12 旧包解析为空、向后兼容。
- **1.28.2 智能集合**：到期/薄弱/最近出错/新入待学/阅读回炉/多义待巩固六个只读动态视图（不入库、不进备份），抽屉入口 + 集合→词表→详情两级导航；`JournalDatabase` 层可测。
- **1.28.3 批量编辑与单步撤销**：集合词表长按多选，批量加/移标签、放入/移出卡片夹、标记已掌握、重置进度、从词库移出（保留全局词条）；撤销快照存 `learning_meta` 单槽、整步逆序回退、不进备份。
- **1.28.4 导入冲突透明度**：预览显示「N 已在词库、只补空不覆盖」；去重与保守合并沿用既有正确逻辑，明确不引入覆盖模式。
- **1.28.5 性能**：集合取词由逐词 `wordById`（N+1）改批量 `wordsByIds`；`headwordKeysPresent` 走 `headword COLLATE NOCASE` 索引；集合列表 LazyColumn 虚拟化 + 400 显示上限。修复 `AndroidJournalDatabase` 文本绑定下「表达式 vs 参数」比较需 `CAST` 的一处隐性缺陷。
- **可失败回归**：全量 JVM **93 套件 / 1006 用例，0 失败、0 错误、0 跳过**，26 个任务全部实际执行；新增 `MigrationV15Test`(7)/`SmartCollectionStoreTest`(8)/`BatchEditStoreTest`(10) 与 `BackupCodecTest`/`WordImporterTest` 扩充，含可失败负对照。最终 release 门禁读数与 APK 哈希见下方正式产物区。
- **正式产物**：[ciyi-1.28.1-78-release-df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9.apk](dist/ciyi-1.28.1-78-release-df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9.apk)，**10,865,094 字节**，SHA-256 `df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9`（2026-12-20 门禁重跑产物）。唯一离线门禁 BUILD SUCCESSFUL，非 debuggable、无 `INTERNET`、签名证书与本机 debug.keystore 一致，证据校验器 14 项负对照通过。上一趟门禁产物 `0daf6e80d26333225b716ee0f3c39dd753f8da2a71e23a44463cd156c62351ad`（10,865,094 字节）保留为上一趟产物。
- **证据边界**：1.28 集中真机验收 7 项（迁移 v14→v15、标签增删与备份恢复、集合计数、批量五操作+撤销、导入透明不覆盖、无障碍/响应式、大词库观感）为真机人工验收项；TTS 音频、录音/回放、SAF 导入与部分抽屉导航页设备截图记 **not-run**，未补造证据。设备基线全程逐字节保持。

## 1.24.4 (72) — 2026-11-29

- **设计令牌与共享组件**：颜色与字体集中在 `Theme.kt`，新增非颜色令牌覆盖间距、圆角、尺寸、动效与透明度；共享 `CiyiChoiceChip`、`CiyiPanel`、`CiyiSwitchRow`、`CiyiValueRow`、`CiyiState`、分区标题与说明组件，设置、统计、徽章墙和核心学习界面不再各自复制交互样式。
- **响应式与可读性**：顶栏在大字号、窄屏和横屏自动换行；卡片密度只调整间距，不缩小系统缩放后的文字；拼写格按实际文本高度增长，拼写页整体可滚动并避免重复扣除系统输入法高度；公共副标题、正面、预测、日历值与悬浮词头不无故截断。设置页改为单一 LazyColumn，头部、搜索框与结果共同为系统键盘让位；搜索结果等待新布局测量完成并连续稳定后做最小可见位移，目标尚未进入可见组合时再强制滚动到目标 item，避免清空按钮被状态栏裁切。两倍字号横屏曾出现同包一败一过的定位竞态，稳定门控与可失败变异已加入，最终方向复测以本轮证据为准。
- **触控、状态与无障碍**：核心图标、进度详情、词库重命名／删除、朗读和拼写键盘达到 48dp；评分 chip 使用正确 Button／RadioButton 角色，选中态同时用填充、边框和固定标记，不只靠颜色；徽章卡与状态块保留完整合并语义。
- **拿卡遮罩隔离**：全屏遮罩消费普通指针，顶栏、学习模式切换、卡片评分、滚动、朗读和拼写输入同步禁用普通动作与无障碍动作；长按拿起仍由外层手势处理，关闭和分区选择保留语义替代入口，不增加可误触底层的普通 clickable。
- **Compose 计算边界**：统计今日文本测量与拼写格规划使用稳定 remember 边界；潜在非 Lazy 抽屉与 recomposition 风险只记为待测项，没有基准时不宣称帧率或性能提升。未引入 Compose UI Test 离线依赖。
- **正面档位可达性**：正面非拥挤分支的档位 `FlowRow` 显式占满宽度，修掉 1080×2340＋2 倍字号下容器只有 6 px 宽、第二片“生词”整节点被无障碍树剪掉（TalkBack 读不到、评分点不到）的缺陷；常驻手势说明在正面展开选择器时不再与档位叠画，背面仍保留该说明。宽度守卫与说明条件连同三个变异对照一并进 JVM 回归。
- **整屏覆盖页的无障碍隔离（本轮修，设备复验待完成）**：学习统计、学习记录等应用内整屏覆盖页原先把被盖住的刷卡页留在无障碍树内——模拟器实测该分支含 27～29 个陈旧节点、其中 7 个带交互属性——全屏卡面手势面、模式切换容器、打开词库与设置、搜索词条、学习统计、导入词本、进度详情触发条——视觉不可见却可被 TalkBack 聚焦，另有重复的库名与模式切换文案共 11 条。现在 `AppRoot.kt` 在 `detailId != null || screen != "feed" || vm.setupGuideVisible || vm.personalEditorId != null` 时给抽屉内容槽的 `ScreenFrame` 挂上 `Modifier.clearAndSetSemantics { }`，整支摘除被盖页语义；抽屉仍由 `ModalNavigationDrawer` 自行处理，`AlertDialog` 独立窗口本就无此问题，长按拿卡遮罩运行在 `screen == "feed"`，其底屏指针隔离证据不受影响。取证侧同步在统计页与学习记录页两帧要求该组节点计数为 0，量具自测以修前真实帧证明判定既非空也非恒红。**该修法尚未经设备复验**：需重装新包后由核心矩阵证明覆盖页帧零泄漏，真机 TalkBack 朗读仍未做。证据与判定口径见 [自测报告 §70.8 与 §70.11](docs/自测报告.md)。
- **可失败回归**：最近一次完整 JVM 为 **82 套件 / 861 用例，0 失败、0 错误、0 跳过**，26 个任务全部实际执行；最新定向回归为 **1 套件 / 27 用例，0 失败、0 错误、0 跳过**（覆盖页语义摘除守卫；把摘除分支改成永不摘除后同一套件真实翻红，改回后重跑通过），最终 release 门禁仍须重跑。源码机械守卫覆盖令牌接线、共享组件调用、遮罩指针与语义隔离、覆盖页底屏语义摘除接线、设置搜索的 IME／新布局时序／最小可见位移／目标未附着兜底，并保留可失败变异对照。
- **证据边界**：1.24 模拟器范围、稳定帧与 transient 帧口径、恢复审计和一次性真机清单见 [自测报告 §70](docs/自测报告.md#70-124-界面设计系统与整体-ui-优化阶段收口2026-11-29)。数据库仍 v11、备份仍 schema 10，无新增权限或 `INTERNET`；TalkBack 实机朗读、真实 TTS、真机端到端和性能基准仍按实际未执行项登记。

## 1.23.3 (68) — 2026-11-28

- **独立徽章墙**：抽屉「学习工具」与统计页顶栏新增入口，保留各自返回目标；展示总览、全部／已解锁／未解锁筛选、七个分类、进度、状态、解锁日期与来源。空态、长文本、大字号、横屏和窄屏均有模拟器证据。
- **低打扰与可访问性**：徽章默认只在墙内展示，不新增弹窗、通知、音效或可点击徽章卡；每张卡合并为完整无障碍节点。个人挑战既有的一次性恭喜原样保留。
- **阶段内实现**：1.23.1 建立 18 个稳定徽章 ID 与纯规则模型；1.23.2 建立单调解锁身份、v11 数据库表、schema 10 备份和恢复投影；1.23.3 完成展示与导航。前两个小版本未单独发布。
- **可失败回归与设备证据**：全量 JVM **81 套件／832 用例，0 失败、0 错误、0 跳过**；模拟器独立复核 **22/22**，9 项负对照全部成立，实验后数据库与 SharedPreferences 逐字节恢复。详见 [自测报告 §69](docs/自测报告.md#69-123-徽章目录持久化与徽章墙阶段收口2026-11-28)。
- **正式交付**：[ciyi-1.23.3-68-release-e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3.apk](dist/ciyi-1.23.3-68-release-e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3.apk)，**10,733,990 字节**，SHA-256 `e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3`。唯一离线门禁 **78 个任务全部执行，BUILD SUCCESSFUL in 2m 56s**，Lint **0 Error**、无 Kotlin `w:`／`e:`；release、非 debuggable、无 `INTERNET`，runId `2026-11-27T22-00-37-250Z`。证据见 [sidecar](dist/ciyi-1.23.3-68-release-e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3.apk.json)。
- 数据库升至 v11、备份升至 schema 10，无新增权限或 `INTERNET`。真实设备升级、MERGE／REPLACE、系统换机、通知／TTS 与电源／时间边界记 **not-run**。

## 1.22.6 (65) — 2026-11-28

- **统一本机设置快照**：新增 `LocalSettingsSnapshot` 与 `LocalSettingsStore`，集中处理平铺设置编码、安全解码和版本迁移。`MainViewModel`、自动备份与提醒计划统一从同一快照读取；错误类型、非法枚举、坏 JSON 与越界数值安全回退。
- **无损迁移与未来版本保护**：仅在本机存在已知设置且版本缺失／较旧时写入 canonical 快照；全新安装、只有引导／时间线／未知键时不迁移。当前版本幂等，未来版本包括 `Long.MAX_VALUE` 不降级写回；旧七键提醒继续迁移为四类计划，结构化 JSON 优先。
- **备份与换机说明**：设置页「备份与换机」新增说明卡与 SAF 导出／恢复入口，明确完整 JSON 内容、系统云备份边界、私有自动快照不随系统规则迁移、SHA-256 只校验完整性，以及主题、提醒开关、会话等本机状态不会被 JSON 覆盖。
- **预设确认与保护字段**：预设确认改用深色 `ModalBottomSheet`，只在 `updateSettings` 成功且算法未切换时关闭。模拟器应用「轻量」只改变 6 个学习设置，算法、提醒、外观、统计、卡片显示、备份与活动权重等保持不变；取消预设不写入。
- **可失败回归**：新增 `LocalSettingsSnapshotTest` 10 例与设置接线测试 3 例，并修正 3 个仍要求旧 SharedPreferences 直接映射的接线断言。首次全量预检的 3 个失败如实保留，修复后 **77 套件／798 用例，0 失败、0 错误、0 跳过**。
- **模拟器证据**：完整 JSON 导出为 schema 9、2,699,319 字节；56 个旧输入键全部保留，只新增结构化提醒与快照版本；恢复选择器取消前后偏好逐字节一致；实验后数据库与偏好恢复基线。详见 [自测报告 §68](docs/自测报告.md#68-1226-备份说明设置迁移与阶段验收清单2026-11-28)。
- **正式交付**：[ciyi-1.22.6-65-release-32351202759cbb4e552db8ea06378b809ea2232ec2207dacc98fbf9de8bbfc49.apk](dist/ciyi-1.22.6-65-release-32351202759cbb4e552db8ea06378b809ea2232ec2207dacc98fbf9de8bbfc49.apk)，**10,701,222 字节**，SHA-256 `32351202759cbb4e552db8ea06378b809ea2232ec2207dacc98fbf9de8bbfc49`。唯一离线门禁 **78 个任务全部执行，BUILD SUCCESSFUL in 2m 51s**，Lint **0 Error**；APK 回读为 release、`application-debuggable=false`、无 `INTERNET`。runId `2026-11-27T20-00-38-411Z`，证据索引见 [sidecar](dist/ciyi-1.22.6-65-release-32351202759cbb4e552db8ea06378b809ea2232ec2207dacc98fbf9de8bbfc49.apk.json)。
- 数据库仍 v10、备份仍 schema 9，无新增权限或 `INTERNET`。真实设备集中验收、TTS、通知听感／振感、自然到点／Doze／省电策略、进程被杀／断电、SharedPreferences 磁盘写失败、设备端到端恢复故障与真实时间／时区变化记 **not-run**。

## 1.22.5 (64) — 2026-11-28

- **本地提醒四类规则**：总开关与所有规则默认关闭，支持到期复习、每日目标、新词计划和完全自定义。到点重新读取本机数据，无到期卡、目标已完成或无新词时不发送对应通知；同刻优先级为到期复习 → 每日目标 → 新词计划 → 自定义。
- **防打扰与可控投递**：支持按星期启用、跨午夜免打扰、每日通知上限、声音／震动／横幅及稍后提醒。普通规则与稍后提醒共用单个下一次闹钟，到点统一判定；迟到两小时内可补投，冷启动也会补投已到计划。
- **迁移与系统边界**：旧七键提醒设置迁移为四类计划；提醒参数可随备份迁移，但总开关与规则开关只保留在本机，换机后不会主动打扰。Boot、时间与时区变化后重排；Android 37 使用十分钟窗口的非精确闹钟，不申请精确闹钟权限。
- **可失败回归与设备验证**：定向 JVM **6 套件／55 用例**通过；最终离线门禁 **78 个任务全部执行，BUILD SUCCESSFUL in 3m**，独立汇总 **76 套件／785 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。模拟器 **16／16 场景通过**，实验后数据库与偏好基线已恢复，详见 [自测报告 §67](docs/自测报告.md#67-1225-本地提醒2026-11-28)。
- **正式交付**：[ciyi-1.22.5-64-release-f92a9e62ddacefa681085a9c8651590af53401d06fe036d60894303355f6f29f.apk](dist/ciyi-1.22.5-64-release-f92a9e62ddacefa681085a9c8651590af53401d06fe036d60894303355f6f29f.apk)，**10,684,838 字节**，SHA-256 `f92a9e62ddacefa681085a9c8651590af53401d06fe036d60894303355f6f29f`。APK 回读为 release、`application-debuggable=false`、无 `INTERNET`，签名证书 SHA-256 `ebafc00a83cfff69a64af8669288e995640d9b266f5e832da0f113053a99b80f`，与本机 debug.keystore 一致。runId `2026-11-27T18-04-43-760Z`，证据索引见 [sidecar](dist/ciyi-1.22.5-64-release-f92a9e62ddacefa681085a9c8651590af53401d06fe036d60894303355f6f29f.apk.json)。
- 数据库仍 v10、备份仍 schema 9，无新增权限或 `INTERNET`。真实设备 TTS、真机端到端、自然到点／Doze／省电策略、真机通知听感／振感、进程被杀／断电、SharedPreferences 磁盘写失败、设备端到端恢复故障、空自定义夹升级与算法切换并发、真实系统时间回拨／时区／夏令时变化记 **not-run**。

## 1.22.4 (63) — 2026-11-27

- **每日目标活动权重**：设置目录增至 11 组／45 项。活动模式默认关闭；开启后按当天不同单词统计新词、复习与专项练习，权重范围 1–20。拼写默认不计入，可单独 opt-in 并配置权重，不使用 0 或负权重。
- **原始与加权双读数**：目标环、刷词顶栏、统计页和漏学补偿同时区分原始词数、活动次数与加权单位。普通统计、日历、里程碑和个人挑战仍使用原始口径；拼写计入目标时不声称计入有效学习时长。
- **历史口径保护**：当前权重随设置进入完整备份与自动快照；历史规则按业务日保存在本机时间线，不随备份迁移、不追溯改写历史打卡。同日修改替换当天规则，较早规则保留；导入设置的时间线写入与回滚保持同一原子编辑。
- **可失败回归与设备验证**：JVM 全量重跑独立汇总 **71 套件／744 用例，0 失败、0 错误、0 跳过**。模拟器覆盖默认关闭、20 倍上限、拼写 opt-in、原始 2 词／活动 5 次／加权 45、历史业务日规则、挑战 2／300 词、动态文案与冷启动持久化，详见 [自测报告 §66](docs/自测报告.md#66-1224-每日目标活动权重2026-11-27)。
- **正式交付**：[ciyi-1.22.4-63-release-bee52566f6874df15598100dccef519b9bf07ed68670e35975c500694b8f113b.apk](dist/ciyi-1.22.4-63-release-bee52566f6874df15598100dccef519b9bf07ed68670e35975c500694b8f113b.apk)，**10,635,626 字节**，SHA-256 `bee52566f6874df15598100dccef519b9bf07ed68670e35975c500694b8f113b`。完整门禁 **78 个任务全部执行，BUILD SUCCESSFUL in 3m 2s**，Lint **0 Error**；回读为 release、`application-debuggable=false`、无 `INTERNET`，签名证书与本机 debug.keystore 一致。runId `2026-11-27T14-55-41-960Z`，证据索引见 [sidecar](dist/ciyi-1.22.4-63-release-bee52566f6874df15598100dccef519b9bf07ed68670e35975c500694b8f113b.apk.json)。
- 数据库仍 v10、备份仍 schema 9，无新增权限或 `INTERNET`。真实设备 TTS、真机端到端、进程被杀／断电、SharedPreferences 磁盘写失败、设备端到端恢复故障、空自定义夹升级与算法切换并发、系统时钟回拨／时区／夏令时变化记 **not-run**。

## 1.22.3 (62) — 2026-11-27

- **卡片显示自由**：设置目录增至 11 组／44 项，新增字段顺序、内容密度与进入卡片自动朗读。词性、音标、释义、例句、助记、个人笔记可分别显隐并调整顺序；默认顺序保持旧卡面行为，词头与朗读按钮固定，卡片手势不开放重映射。
- **真实卡面实时预览**：预览与学习卡共用字段渲染，不创建学习卡、不评分、不改学习记录。密度只调整间距，不缩小字号；背面仅在内容真高出容器时滚动。1.5 倍字体下为评分按钮增加系统导航栏安全区。
- **自动朗读边界**：只在卡片落定、前台计时有效、总开关开启且引擎 READY 时发起；入队只建立 pending，只有 `onDone` 才标记完成。同步拒绝与异步失败共用每卡最多两次尝试，`QUEUE_FLUSH`／主动停止标记中断且不自动重试；完成事件用无界 Channel 保留，快速连翻不丢中间事件。
- **自动快照策略**：新增总开关与 1–20 份保留策略，手动导出与自动快照携带相同显示／备份设置；关闭后不再生成 V2 操作前快照，但旧数据库迁移前保护仍执行。重置、删除与恢复确认按实际策略提示，不再无条件声称会保存快照。
- **可失败回归与设备验证**：返修前定向 JVM 6 套件／84 例通过；全量预检 42 个任务实际执行，独立汇总 **68 套件／713 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。模拟器覆盖排序／显隐、密度、快照开关与保留边界、动态提示、无 TTS 回退、横竖屏、1.5 倍字体、1800 字笔记滚动、左右手与上下滑语义；下滑回看与背面滚动均不新增评分，基线已恢复。详见 [自测报告 §65](docs/自测报告.md#65-1223-卡片显示自由自动朗读与备份策略2026-11-27)。
- **返修与独立复核**：自动朗读改为引擎完成事件驱动，同步拒绝与异步失败共用有限重试预算，中断不重试；手动导出与自动快照共享 39 键设置投影并补齐漏存字段，迁移前保护遵守保留份数。返修后定向 4 套件／28 用例通过；只读独立审查未发现可复现缺陷，但未覆盖真实 TTS 回调时序、Compose 前后台切换、v1 实际升级与快照写入／删除失败。
- 最终完整门禁 `--offline` 下 **78 个任务实际执行**、`BUILD SUCCESSFUL in 4m 17s`；JVM **70 套件／723 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.22.3-62-release-5c6a73d1d9f14ec76623a29651267691a1acfeef4b91e58fb6f382b39be20128.apk](dist/ciyi-1.22.3-62-release-5c6a73d1d9f14ec76623a29651267691a1acfeef4b91e58fb6f382b39be20128.apk) 为 **10,619,242 字节**，SHA-256 `5c6a73d1d9f14ec76623a29651267691a1acfeef4b91e58fb6f382b39be20128`；回读为 release、非 debuggable、无 `INTERNET`。日志见 [build.log](output/release-gate/2026-11-26T23-48-40-549Z/build.log)，证据索引见 [sidecar](dist/ciyi-1.22.3-62-release-5c6a73d1d9f14ec76623a29651267691a1acfeef4b91e58fb6f382b39be20128.apk.json)；独立核验 [verification.json](output/release-gate/2026-11-26T23-48-40-549Z/verification.json) 与 [二次复核日志](output/release-gate/2026-11-26T23-48-40-549Z/verification-recheck.log) 通过，8 项检查、15 项负对照与 6 项 `not-run` 均显式输出，核验记录自身纳入 73 文件 SHA-256 索引。
- 返修前完整门禁产物 [ciyi-1.22.3-62-release-534316c5745b6bbacaa339a8038380ed4988f29f631a0686d2682904c8a2ff7c.apk](dist/ciyi-1.22.3-62-release-534316c5745b6bbacaa339a8038380ed4988f29f631a0686d2682904c8a2ff7c.apk)（SHA-256 `534316c5745b6bbacaa339a8038380ed4988f29f631a0686d2682904c8a2ff7c`，runId `2026-11-26T23-28-47-888Z`）仅保留为历史证据，不代表最终交付。
- 数据库仍 v10、备份仍 schema 9，无新增权限或 `INTERNET`。真实设备 TTS 音频与未触达组合、真机端到端、进程被杀／断电、SharedPreferences 磁盘写失败、设备端到端恢复故障、空自定义夹升级与算法切换并发设备注入记 **not-run**。

## 1.22.2 (61) — 2026-11-26

- **设置预设与高级自定义**：设置页新增「快速设置」，提供轻量／均衡／专注三档预设。预设只改变 14 个学习行为字段，算法、提醒、外观、挑战和统计等 27 个字段受保护；不保存预设 ID，任一白名单字段变化后显示「自定义配置」。高级自定义覆盖每日目标、新词／复习上限、队列配比、卡片行为、重现与补偿，全部通过 `MainViewModel.updateSettings` 提交。
- **三步引导配置**：手动入口可重复使用，按每日目标、学习队列、拼写与补偿三步保存草稿，完成时一次批量提交；返回或「稍后设置」不写草稿。横屏下步骤与草稿保持；第 2／3 步系统返回回上一步，第 1 步返回等同跳过并回设置页。
- **新安装自动引导**：仅对未标记、无用户数据且设置完全默认的安装显示；空自定义夹或改名的默认夹视为已有数据。覆盖层消费触摸、禁用抽屉手势并屏蔽前台学习计时。完成或跳过才写本机 `setup_guide_seen`，该标记不进设置、数据库或备份；已有用户启动不显示。
- **模型与可失败回归**：新增 `SettingsPresetsTest` 9 例与 `SettingsSetupWiringTest` 10 项机械守卫，覆盖白名单／保护字段、资格正反例、真实 SQLite 用户数据检测、ViewModel 唯一写入、路由、交互与计时屏蔽、seen 时机、算法切换竞争及从未存在 ID 的负对照。
- **修复引导补偿永久加载**：`BacklogRow` 区分真实加载与引导估算；第 3 步显示「按当前目标估算」，不再把没有预览数据误显示成「正在读取学习记录…」。源码变异与设备截图均验证该修复。
- **修复引导保存竞争**：算法切换期间 `updateSettings` 明确拒绝后续设置；引导完成此时不写 seen、不关闭页面，保留草稿并提示稍后重试，避免误以为配置已保存。
- 模拟器已覆盖轻量／专注预设、45 分钟自定义与 601 分钟拒绝、手动引导完成／跳过／横屏、全新安装自动引导、右滑屏蔽、重启不再显示、已有用户不显示及基线恢复；预设与引导字段变异负对照均通过，详见 [自测报告 §64](docs/自测报告.md#64-1222-设置预设高级自定义与引导配置2026-11-26)。
- 数据库仍 v10、备份仍 schema 9，无新增权限或 `INTERNET`。完整门禁 `--offline` 下 **78 个任务实际执行**、`BUILD SUCCESSFUL in 2m 57s`，JVM **66 套件 / 692 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.22.2-61-release-6c0959f4af4836d514e71b685264f98ec5bec26b7aa77087c807f2b6fd6a49bc.apk](dist/ciyi-1.22.2-61-release-6c0959f4af4836d514e71b685264f98ec5bec26b7aa77087c807f2b6fd6a49bc.apk) 为 **10,602,858 字节**，SHA-256 `6c0959f4af4836d514e71b685264f98ec5bec26b7aa77087c807f2b6fd6a49bc`；回读为 release、非 debuggable、无 `INTERNET`。日志见 [build.log](output/release-gate/2026-11-26T21-45-05-722Z/build.log)，证据索引见 [sidecar](dist/ciyi-1.22.2-61-release-6c0959f4af4836d514e71b685264f98ec5bec26b7aa77087c807f2b6fd6a49bc.apk.json)；独立核验 [verification.json](output/release-gate/2026-11-26T21-45-05-722Z/verification.json) 通过，8 项检查、15 项负对照与 6 项 `not-run` 均显式输出；核验记录自身纳入 69 文件 SHA-256 索引，最终复核见 [verification-recheck.log](output/release-gate/2026-11-26T21-45-05-722Z/verification-recheck.log)。其余设置项及设置页横屏／大字号、真机端到端、进程被杀／断电、SharedPreferences 磁盘写失败、设备端到端恢复故障、空自定义夹升级与算法切换并发设备注入均记 **not-run**。

## 1.22.1 (60) — 2026-11-26

- **完整设置页**：抽屉新增「设置」入口，提供 10 个分组、39 个设置项；分组可折叠，搜索按中文／英文标题、摘要与关键词匹配，命中分组自动展开，空结果提供关键词提示。设置页统计入口保留来源，系统返回回到设置页。
- **分项恢复默认**：`SettingsCatalog` 作为搜索、渲染顺序与重置逻辑的单一来源；每个非默认项和分组都可确认后恢复。所有修改继续走 `MainViewModel.updateSettings`，算法恢复 SM-2 会重算排期但不重置进度，提醒恢复默认会关闭本地通知，不删除词库、学习记录或个人笔记。
- **保持现有边界**：不新增设置键、数据库迁移、备份 schema 或权限；不加入设置预设、实时卡片预览、每日目标活动权重和新提醒类型。提醒继续复用 Android 13+ 通知权限链路，设置页打开时不计学习时间。
- **可失败测试**：新增 `SettingsCatalogTest` 13 例，覆盖目录唯一性与覆盖、空白／大小写／多词搜索、无匹配、逐项隔离重置、时间组合重置、分组隔离、未知 ID 幂等、39 项 UI 分支机械一致、从未存在的 item id 负对照和权限感知回调。定向结果为 **1 套件 / 13 用例，0 失败、0 错误、0 跳过**。
- **模拟器修复与验证**：修复搜索词变化后旧滚动位置遮住命中分组，以及从设置进入统计后系统返回错误回到刷词页；复测通过。通知权限拒绝时开关保持关闭，允许后登记活动 `RTC_WAKEUP` 闹钟 1 个，关闭后为 0；数据库与偏好按基线哈希恢复，详见 [自测报告 §63](docs/自测报告.md#63-1221-完整设置页搜索折叠与分项重置2026-11-26)。
- 完整门禁通过：`--offline` 下 **78 个任务实际执行**、`BUILD SUCCESSFUL in 3m 58s`，JVM **64 套件 / 673 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.22.1-60-release-7fe1caa5bdbdfb651db70a56ed511d39640bd1e56f69091120d3209e5b098018.apk](dist/ciyi-1.22.1-60-release-7fe1caa5bdbdfb651db70a56ed511d39640bd1e56f69091120d3209e5b098018.apk) 为 **10,553,706 字节**，SHA-256 `7fe1caa5bdbdfb651db70a56ed511d39640bd1e56f69091120d3209e5b098018`，回读为 release、非 debuggable、无 `INTERNET`。日志见 [build.log](output/release-gate/2026-11-26T10-27-39-791Z/build.log)，证据索引见 [sidecar](dist/ciyi-1.22.1-60-release-7fe1caa5bdbdfb651db70a56ed511d39640bd1e56f69091120d3209e5b098018.apk.json)；独立核验 [verification.json](output/release-gate/2026-11-26T10-27-39-791Z/verification.json) 通过，8 项检查、15 项负对照与 5 项 `not-run` 均显式输出；核验记录自身纳入 67 文件 SHA-256 索引，最终复核见 [verification-recheck.log](output/release-gate/2026-11-26T10-27-39-791Z/verification-recheck.log)。真机端到端、进程被杀与断电、SharedPreferences 磁盘写失败、设备端到端恢复故障，以及其余设置项与横屏／大字号设备回归均记 **not-run**。

## 1.21.6 (59) — 2026-11-26

- **证据生命周期**：完整发布门禁将构建日志、全部 JUnit XML 与 Lint XML 归档到本轮 `output/release-gate/<UTC时间>/reports/`，保留原文件时间戳，并为每个归档文件记录 SHA-256；sidecar `schemaVersion: 2` 把归档路径绑定到由起始时间生成的 `runId`，并核验 APK／报告时间戳处于本轮构建区间。后续构建覆盖 `app/build` 不再破坏历史验收证据。
- **离线证据核验**：`tools/release-gate.cjs --verify-evidence <sidecar>` 只使用 Node 内置模块，在查找 JDK／SDK 前分流，不读取 `signer.keystore` 或依赖 `C:/Users`。逐项核验源码版本、交付 APK 实哈希与字节数、sidecar 文件名、归档证据哈希、构建日志、JUnit／Lint 读数，以及 README／CHANGELOG／使用说明的版本和 APK 哈希锚点；输出 `pass` 与显式 `not-run`。
- **可失败自检**：版本不匹配、APK／归档哈希改位、runId 与归档路径解绑、JUnit 路径穿越、JUnit 汇总失败、同一 XML 后续 suite 失败、Lint 双引号 Error、Lint 单引号 Error、Lint Fatal、文档版本锚点缺失、not-run 被清空必须被拒绝；另生成从没存在过的随机串并确认扫描为 0，再用已知包名确认扫描器能命中，避免恒真。最终交付件、构建读数与独立核验结果在本轮完整门禁后回填，文档哈希回填后再运行 `--verify-evidence`。
- 完整门禁通过：`--offline` 下 **78 个任务实际执行**、`BUILD SUCCESSFUL in 4m 9s`，JVM **63 套件 / 660 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.21.6-59-release-edf9d442b5bf241b7d3a7ef697a9000f09f372704bcd390116f0c843b622c3cc.apk](dist/ciyi-1.21.6-59-release-edf9d442b5bf241b7d3a7ef697a9000f09f372704bcd390116f0c843b622c3cc.apk) 为 **10,520,938 字节**，SHA-256 `edf9d442b5bf241b7d3a7ef697a9000f09f372704bcd390116f0c843b622c3cc`，独立回读为 release、非 debuggable、无 `INTERNET`，签名证书 SHA-256 `ebafc00a83cfff69a64af8669288e995640d9b266f5e832da0f113053a99b80f` 与本机 debug.keystore 一致。日志见 [build.log](output/release-gate/2026-11-26T08-47-31-183Z/build.log)，证据索引见 [sidecar](dist/ciyi-1.21.6-59-release-edf9d442b5bf241b7d3a7ef697a9000f09f372704bcd390116f0c843b622c3cc.apk.json)；独立离线核验 [verification.json](output/release-gate/2026-11-26T08-47-31-183Z/verification.json) 通过，8 项检查、15 项负对照与 5 项 `not-run` 均显式输出，核验记录自身也纳入 66 文件 SHA-256 索引。
- 本版只改版本与发布工具，不改学习行为、数据库版本、备份 schema、权限集合或界面。模拟器 UI 回归、真机端到端验收、真实进程死亡／断电、SharedPreferences 磁盘写失败与设备端到端恢复均记 **not-run**。当前 1.21.6 debug 包因 `debuggable=true` 被拒，1.21.5 旧 release 包因版本不匹配被拒，`-x :app:lintRelease` 绕过参数被拒。

## 1.21.5 (58) — 2026-11-26

- **学习计时边界**：顶栏进度详情状态上提到应用根层，前台学习统一由纯谓词判定；进度详情与挑战恭喜弹窗打开时停止计时。刷卡终页、拾词、重置与词库遮挡不再计时，拼写加载、保存失败、判题、总结、成员选择等阻断状态也不再计时，输入可用性 `interactive` 与计时 `timingActive` 保持分离。
- **协程状态收尾**：I/O 路径不再用 `runCatching` 吞掉取消；新增锁外清理 helper，覆盖协程等待锁时被取消的情况。分页与拼写加载使用代际防止旧任务清掉新状态，词库包导入、普通导入与恢复操作均由 `finally` 复位忙碌标志；恢复未完成结果处理时重建学习界面。
- **已提交事实保护**：导入、删除与恢复的数据库提交采用不可取消交接；恢复提交后同步失败保留重试状态，只重试界面同步，不重放事务。旧会话偏好清理成功后才确认待办导入设置，避免重启后旧续读复活。
- 新增 23 例 JVM 测试，覆盖定向 **3 套件 / 37 用例**。取消吞噬、锁内清理、弹窗计时、导入标志、不可取消交接、恢复重放、确认顺序、导出取消八组反向变异均使对应测试转红；还原后的最终完整门禁实际执行 **78 个任务**，`BUILD SUCCESSFUL in 2m 30s`，JVM **63 套件 / 660 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。早先定向复绿日志含 `FROM-CACHE`，不作为独立执行证据，最终读数取自完整门禁。
- 交付件 [ciyi-1.21.5-58-release-9fd49502980975157258f69bffb0d7d8b536e4ffda133e52bd05dbc27408290d.apk](dist/ciyi-1.21.5-58-release-9fd49502980975157258f69bffb0d7d8b536e4ffda133e52bd05dbc27408290d.apk) 为 **10,520,938 字节**，SHA-256 `9fd49502980975157258f69bffb0d7d8b536e4ffda133e52bd05dbc27408290d`；独立回读为 release、非 debuggable、无 `INTERNET`，签名证书与本机 debug.keystore 一致。完整日志见 [build.log](output/release-gate/2026-11-26T06-15-52-417Z/build.log)，[APK sidecar](dist/ciyi-1.21.5-58-release-9fd49502980975157258f69bffb0d7d8b536e4ffda133e52bd05dbc27408290d.apk.json) 固化身份与测试读数；当前版本 debug APK、旧版本 1.21.4 APK 与 `-x :app:lintRelease` 负对照均被拒绝。
- 模拟器计时三腿通过：普通 **9,672 / 预期 8,160 ms**；进度详情 **25,066 / 预期 23,410 ms**、保持 **57,243 ms**；挑战恭喜 **15,178 / 预期 14,391 ms**、保持 **30,008 ms**。同一趟输出 `TIMING_DEVICE_OK` 与 `TIMING_DEVICE_RESTORED`，数据库与偏好哈希恢复为 `4b59e505…` / `8867898e…`，全部表与 Downloads 一致，见 [恢复记录](output/audit125/restore-2026-11-26T06-34-18-086Z.json)。未改变评分、翻卡、挑战达成、数据库版本、备份 schema 或权限集合；未做真机验收，真实进程死亡／断电、SharedPreferences 磁盘写失败与设备端到端恢复仍记 **not-run**。

## 1.21.4 (57) — 2026-11-26

- **导入资源边界**：APKG 与词库 ZIP 统一改为有界流式读取，按实际解压字节限制 entry 数、单 entry、总展开体积；`manifest.json` 另有独立上限，目录与被跳过项目也计入限额，超限返回中文错误。
- **保持导入语义**：APKG 找到 collection 后立即返回，不扫描尾部；词库包分两遍读取，只物化 manifest 引用的 TSV，重复 entry 仍由最后一项覆盖，manifest 不能把自己再当 TSV 导入。新增 17 例覆盖精确边界、跳过项、manifest 与提前返回；定向 3 套件 / 34 用例通过。四类限额变异分别使 1／3／2／1 例转红，manifest 自引用守卫变异使 1 例转红，均立即还原并复绿。
- 完整门禁通过：`--offline` 下 **78 个任务全部实际执行**，`BUILD SUCCESSFUL in 2m 23s`；JVM **61 套件 / 637 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.21.4-57-release-753acbad9a20eb98b0c9fe2082e1932d3afbe8aee5505f70934596d3d6f178a8.apk](dist/ciyi-1.21.4-57-release-753acbad9a20eb98b0c9fe2082e1932d3afbe8aee5505f70934596d3d6f178a8.apk) 为 **10,504,554 字节**，SHA-256 `753acbad9a20eb98b0c9fe2082e1932d3afbe8aee5505f70934596d3d6f178a8`，独立回读为 release、非 debuggable、无 `INTERNET`，签名证书与本机 debug.keystore 一致。
- 完整日志见 [build.log](output/release-gate/2026-11-26T04-59-51-962Z/build.log)，[APK sidecar](dist/ciyi-1.21.4-57-release-753acbad9a20eb98b0c9fe2082e1932d3afbe8aee5505f70934596d3d6f178a8.apk.json) 固化产物身份与测试读数；当前版本 debug APK 与 `-x :app:lintRelease` 负对照均被拒绝。不改变 APKG 字段映射、词库差量合并、数据库版本、备份 schema 或权限集合；未做真机验收。

## 1.21.3 (56) — 2026-11-26

- **恢复跨存储一致性**：数据库恢复与「待应用导入设置」现在同事务提交，消除数据库已替换而设置尚未写出的崩溃窗口。启动恢复按已应用令牌区分「补应用」与「只确认」；已确认的旧待办不会再次覆盖用户后来修改的设置。
- **一次提交设置三件套**：导入设置、挑战起始日与已应用令牌同一次 `commit()`；只有提交成功才更新界面状态并执行后续副作用。待办确认按 `key + 原始 JSON` 条件删除，旧确认不能误删新待办；提交或确认失败时保留可重试状态。
- **数据库算法权威**：刷卡与历史「现在重新复习」在写事务内读取 `learning_meta.algorithm`；恢复事务提交后立即同步内存算法，启动补应用只补其他设置，不用旧备份算法覆盖用户后来切换的数据库算法。非法数据库算法继续显式失败，不静默退回 SM-2。
- **导入合并保持原语义**：缺键保留本机值，提醒总开关／渠道开关、主题与强调色仍不随备份覆盖，非法枚举回退，数值继续夹取，统计配置继续沿用既有解析。新增 19 例覆盖事务回滚、空设置、损坏 JSON、重复重放、旧确认与新待办、缺键与非法值、完整失败回滚及数据库算法守卫；定向 **19/19** 通过。去掉完整回滚使 2 例转红，把算法硬编码为 SM2 使 2 例转红，均已还原。
- 完整门禁通过：`--rerun-tasks --no-daemon` 下 **78 个任务全部实际执行**；JVM **60 套件 / 620 用例，0 失败、0 错误、0 跳过**，Lint **0 Error**。交付件 [ciyi-1.21.3-56-release-d344724beb46b2c339af7b9bdf226ea980c29631df71d175cd1d3fed994254ab.apk](dist/ciyi-1.21.3-56-release-d344724beb46b2c339af7b9bdf226ea980c29631df71d175cd1d3fed994254ab.apk) 为 **10,504,554 字节**，SHA-256 `d344724beb46b2c339af7b9bdf226ea980c29631df71d175cd1d3fed994254ab`，独立回读为 release、非 debuggable、无 `INTERNET`，签名证书与本机 debug.keystore 一致。
- 完整日志见 [build.log](output/release-gate/2026-11-26T04-36-54-079Z/build.log)，[APK sidecar](dist/ciyi-1.21.3-56-release-d344724beb46b2c339af7b9bdf226ea980c29631df71d175cd1d3fed994254ab.apk.json) 固化产物身份与测试读数；当前 debug APK 与 `-x :app:lintRelease` 负对照均被拒绝。数据库仍 v10、备份仍 schema 9，不新增权限，不改变 MERGE／REPLACE 与个人内容裁决；真机恢复故障注入未运行。

## 1.21.2 (55) — 2026-11-26

- **唯一发布门禁**：`build-apk.sh` / `build-apk.bat` 统一委托项目内 `tools/release-gate.cjs`。固定全量重跑 JVM 测试、Lint 与 release 构建；拒绝可跳过核心任务的参数；测试与 Lint 报告必须为本轮新产物。
- **构建与产物身份**：直接通过 JDK 运行 Gradle Wrapper 与 `apksigner.jar`，避免 Windows 下 `.bat` 引号问题；校验 Wrapper JAR 固定哈希、Gradle 分发 SHA-256、APK 包名／版本／权限／debuggable／签名证书。交付副本采用版本 + 完整 SHA-256 文件名，并写 JSON sidecar。
- **修复两条 Lint Error**：`android:windowLightNavigationBar` 从基础主题移到 API 27 限定主题；统计页拼写正确率改用 `LocalLocale.current.platformLocale`，不再在 Composable 内直接读取 `Locale.getDefault()`。
- 完整门禁通过：`--rerun-tasks --no-daemon` 下 **78 个任务全部实际执行**；JVM **57 套件 / 601 用例，0 失败、0 错误、0 跳过**；Lint **0 Error**。交付件 [ciyi-1.21.2-55-release-ed3ff5e628c9efc5356150c5d8bae27c3074b4e1e73b3db49a003b1ae8af32ee.apk](dist/ciyi-1.21.2-55-release-ed3ff5e628c9efc5356150c5d8bae27c3074b4e1e73b3db49a003b1ae8af32ee.apk) 为 **10,488,170 字节**，SHA-256 `ed3ff5e628c9efc5356150c5d8bae27c3074b4e1e73b3db49a003b1ae8af32ee`，回读为 release、非 debuggable、无 `INTERNET`，签名证书与本机 debug.keystore 一致。
- 完整日志见 [build.log](output/release-gate/2026-11-25T17-53-24-178Z/build.log)，[APK sidecar](dist/ciyi-1.21.2-55-release-ed3ff5e628c9efc5356150c5d8bae27c3074b4e1e73b3db49a003b1ae8af32ee.apk.json) 固化产物身份与测试读数。负对照已拒绝旧版本 APK、当前 debug APK 和 `-x :app:lintRelease` 绕过参数；未做真机验收。

## 1.21.1 (54) — 2026-11-26

- **本地 Git 与证据基线**：在 `A:/projects/ciyi` 建立可回滚源码基线 `96e609b`，排除构建产物、本机 SDK 配置、密钥与审计证据；本版只升版本号，不改学习、备份或界面行为。
- JVM 全量重跑 **57 套件 / 601 用例，0 失败、0 错误、0 跳过**。release APK 回读为 `com.ciyi.app`、54／1.21.1、`application-debuggable=false`、无 `INTERNET`，签名证书与本机 debug.keystore 一致。
- 件 [dist/ciyi-1.21.1-54-release-ae18d61bcf4522482dc60b6c17219a83e8c2307ac4ed5028de8f11863849cd4f.apk](dist/ciyi-1.21.1-54-release-ae18d61bcf4522482dc60b6c17219a83e8c2307ac4ed5028de8f11863849cd4f.apk)：10,488,182 字节，SHA-256 `ae18d61bcf4522482dc60b6c17219a83e8c2307ac4ed5028de8f11863849cd4f`。核验元数据为 [verification.json](output/release-1.21.1/verification.json)。
- 首次 `lintRelease` 返回 2 条既有错误：`values/themes.xml` 的 API 27 导航栏属性用于 minSdk 26，以及 `StatisticsModules.kt` 在 Composable 内读取默认 Locale。release APK 已在 Lint 失败前组装完成，但本版**不宣称完整发布门禁通过**；两条错误留待 1.21.2 修复。未做真机验收。

## 1.20.6 (53) — 2026-11-25

- **备份合并语义边界审计与集中修复**：同一 `event_key` 的原始 `duration_ms` 不同不再被当成同一修订静默接受，而是拒绝合并并允许用户改用替换恢复；同词、同词库、同时间、同档位但不同事件的多条评分日志不再错误共用一条日志，事件与日志保持一一映射；旧版没有学习事件的评分日志可以匹配本机已绑定日志，不再凭空多插一条；跨表悬空引用、重复业务键与重复行身份在恢复预览前明确拒绝，不再静默跳过。数据库恢复单事务与操作前自动快照保持不变。
- 改动落在 [BackupCodec.kt](app/src/main/java/com/ciyi/app/data/BackupCodec.kt#L162)、[WordRepository.kt](app/src/main/java/com/ciyi/app/data/WordRepository.kt#L1457) 与 [LearningJournal.kt](app/src/main/java/com/ciyi/app/data/LearningJournal.kt#L147)。DB 仍 v10、备份仍 schema 9，权限、设置键、个人内容合并/替换语义和排期算法未改。
- 新增 3 例，门禁 **57 套件 / 601 用例 0 失败、0 错误、0 跳过**；定向 `BackupCodecTest` 34 + `LearningJournalTest` 19＝**53/53**。两组变异对照（去掉词头去重守卫、去掉事件时长冲突守卫）各使指定用例转红，日志为 `2 tests completed, 2 failed`；守卫还原后复绿。出货构建 `--rerun-tasks` 的 44 个任务全部执行。
- 设备（ciyi_test）修复后复验：正常最小备份与正常完整备份均无表变化；时长冲突显示明确拒绝且无表变化；单事件/单日志与双事件/双日志均一一对应；旧版日志不重复；悬空引用在预览前拒绝；真实 schema 2 备份可预览（5 库 / 638 词 / 5 进度 / 6 日志）。修复前对照分别复现了「时长冲突被接受」「双日志 UNIQUE 失败并回滚」「review_log 173→174」「悬空记录被静默跳过」。
- 独立核验 [verification-green.json](output/audit123/verification-green.json) 成功，完整修复前后证据见 [自测报告 §60](docs/自测报告.md#60-1206-备份合并语义边界审计与修复2026-11-25round-123124)。最终模拟器数据库与偏好哈希恢复为 `4b59e505…` / `8867898e…`，全表逻辑相同，本轮设备夹具目录已删除。
- **同件补测恢复决策剩余设备边界（无源码改动）**：完整 REPLACE、个人内容保留本机／使用备份、陈旧选择拒绝后重新确认、拼写同 `attempt_key` 不同内容回滚共 5 条设备案例通过；6 份自动快照各核对 11 组表，13 张稳定帧完成哈希，3 个负对照均能转红。最终 db/prefs、16 张表、显示设置与 Downloads 回到基线，现存两份原始快照按字节还原。独立核验为 [verification.json](output/restore125/verification.json)，详见 [自测报告 §61](docs/自测报告.md#61-1206-恢复决策剩余设备边界核验2026-11-25round-125127无源码改动)。首次快照清单曾受非 root 权限误判，无法证明是否曾有第三份更旧快照被 `KEEP=3` 轮转；进程死亡／断电级快照破坏仍记 not-run。
- **同件再关闭两条历史设备缺口（无源码改动）**：抽屉「词库」段展开→收起→关闭重开仍收起，只有 `drawer_sections` 变为空串；含空格词组 `take off` 走完应用内键盘错拼、空格键、重试、成功与小组总结，系统输入法五阶段均隐藏，学习表零变化。两腿共 12 张稳定帧、7 个变异负对照，独立核验为 [verification-r7-r5.json](output/notrun126/verification-r7-r5.json)，详见 [自测报告 §62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动)。未发现应用源码缺陷，因此不升版本、不重建 APK；最终 db/prefs、16 张表、显示设置、Downloads 与现存两份原始快照恢复基线。
- 件 [dist/ciyi-1.20.6-dev.apk](dist/ciyi-1.20.6-dev.apk)：14,439,352 字节，SHA-256 `97bb4771687bb446179ea70fb58582e1d39d6f87e6690c1376792346c27ca6f7`；53／1.20.6、无 `INTERNET`。既有未测项继续保留：真实设备朗读出声、真实设备手势与键盘手感、横屏/小屏应用内键盘手感、超长背面形成滚动列时的行程损失、进程死亡／断电级快照恢复。

## 1.20.5 (52) — 2026-11-25

- **拼写页改用应用内键盘**（默认）：固定 QWERTY 三行 26 键 + 删除 / 空格 / 检查，键宽按屏宽均分、短行居中、键高 46dp。系统输入法的英文候选条会把正确拼写直接提示出来，练习就废了；要用的话在「拼写」段打开「使用系统输入法」。决策抽成 `core/SpellKeyboard.kt`（含空格键与词长封顶）。
- **字母格重排**：整行水平居中，长词按容器宽度分行，行被填满且后面还有内容时在行尾画 `‐` 表示词未写完（`core/SpellCells.kt` 的 `perRow`/`plan`/`needsHyphen`）。
- **拼写设置补齐**：抽屉「拼写」段新增「进入拼写自动朗读」「使用系统输入法」两项，随设置 JSON 进备份与自动备份，默认值即历史行为。顺带把上一轮脚本包层误吞进「拼写」段的「调度算法」「新词与复习配比」「每日新词/复习上限」归位到「学习」段。
- **修掉自动朗读的错误刷屏**：没有可用 TTS 引擎时，自动朗读不再把「语音引擎初始化失败」刷进底部消息条（`speakWord(headword, quiet)`）；主动点「发音」仍然提示。
- 新增 9 例（`SpellCellsTest` 4 + `SpellKeyboardTest` 5）；三组变异对照（去掉空格键、封顶失效、`perRow` 不夹底）全部转红后还原。门禁 57 套件 / 598 用例 0 失败、`w:`／`e:` 均 0、clean + `--rerun-tasks` 实执行。
- **补测关闭两条历史 not-run**（同见 [自测报告 §59](docs/自测报告.md#59-补测背面提交行程-ab-与恭喜弹窗设备腿2026-11-25round-122无源码改动)，本轮未出新件）：匀速慢拖（1900 ms、起点 0.82 屏高）下**正面与背面的最小提交行程同为 1200 px**（600/900 各 0/3、1200 各 3/3、250 px 对照不推进），1.20.3 之后「背面行程明显更长」不再复现；恭喜弹窗设备腿三条全过——注入偏好后 0 词不弹、提交 1 词立刻弹、正文逐字正确、点「知道了」后消失并写 `challenge_congrats_seen`、冷启不再出现。
- 件 [dist/ciyi-1.20.5-dev.apk](dist/ciyi-1.20.5-dev.apk)：14,439,352 字节，SHA-256 `640177292f79f703e8ca52922421989902771a4f81db8a6c9545b46cd594f42b`；52／1.20.5、无 `INTERNET`；DB v10/schema9 不变。包体比 1.20.4 大 3,951,166 字节，来源是 `app/build.gradle.kts` 里 `debugImplementation(ui-tooling)` 带进的 5 个 debug-only dex（本仓库无 `@Preview` 引用，不是本轮改动，仅记账）。
- 设备（ciyi_test，r10 趟）：51→52 逐表逻辑全等；26 键在位且 `mInputShown=false`；点 z/x/q 落进格子；错答案给「正确拼写 although」并把动作键改名「重新拼写」，照抄后判「拼对了」；换行连字符实测到节点 bounds；切系统输入法→应用内键盘消失、输入法自动弹、点格子与重进页面都弹，切回来恢复 26 键且输入法收起。朗读是否出声、词组含空格词条的整条路径、横屏键盘手感在当轮记 not-run；词组完整路径已由 1.20.6 的 [§62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动) 补测关闭。见 [自测报告 §58](docs/自测报告.md#58-1205-拼写页应用内键盘格子排版与拼写设置2026-11-25round-121)。

## 1.20.4 (51) — 2026-11-25

- **抽屉 10 个分组各自可折叠**：组头是「标题 + 展开/收起 + 箭头」，点它整段正文在下方滑出/收回（`AnimatedVisibility` 竖向展开）；段内控件一个没改、没改名、没挪位。展开状态记本机偏好 `drawer_sections`，**不进备份**（界面习惯不是学习数据）；默认只展开「词库」，因为它是导航入口。
- 语义细节：**没存过**＝默认展开词库，**存过但为空**＝用户主动全收起，两者不混；未知段名（改名或降级回来）直接丢弃且不回落成默认，否则用户收起的段会自己弹开。逻辑抽成 `core/DrawerSections.kt`，原 `SectionLabel` 组件删除。
- 新增 `DrawerSectionsTest` 7 例；变异对照（折叠失效）转红。门禁 55 套件 / 589 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。
- 件 [dist/ciyi-1.20.4-dev.apk](dist/ciyi-1.20.4-dev.apk)：10,488,186 字节，SHA-256 `48060180eb95f755b82d384c1433b69339dea2d28c0edb839dbbe93458a4f2a8`；51／1.20.4、无 `INTERNET`；DB v10/schema9 不变。设备：50→51 覆盖安装逐表逻辑全等；真机断言通过三条（收起段正文确实不可见、点开提醒段正文出现、关开抽屉后展开状态保持且其它段仍收起）；**「收起词库段」这一条在当轮记 not-run**（组头语义被合并到子节点导致多命中，属量具问题；与展开走同一条代码路径并由用例覆盖），已由 1.20.6 的 [§62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动) 补测关闭。见 [自测报告 §57](docs/自测报告.md#57-1204-抽屉分组折叠2026-11-25round-120)。

## 1.20.3 (50) — 2026-11-25

- **翻转跟手**：卡片旋转改为累计半圈数（左滑 +1、右滑 −1），不再在 0↔180 之间走同一条路径；决策与奇偶抽成 `core/CardGestures.kt`（swipe / turnsAfter / showsBack / realign）。你报的「左滑却顺着右滑方向翻」就是这么来的。
- **右滑语义分层**（按你裁定）：左滑＝顺方向翻到另一面；背面右滑＝退回正面；正面右滑＝打开抽屉（卡片不翻）。
- **背面上下滑行程**：竖屏背面原来是**常开**的 verticalScroll，会先吃掉竖向拖拽，Pager 要等它让出来——这就是「背面要滑很长一段」的机制。改用与横屏同构的 `OverflowColumn`（内容真高出盒子才滚），并撤掉背面底部为旧提示条留的 92 dp。
- **提示与反馈**：卡面中部常驻手势说明、底部常驻 caption、白色撤销 pill 全部撤掉；改为**首次提交之前显示一次**说明（提交后写本机偏好，永不再现）。撤销入口只剩抽屉「撤销上一次标记」。底部仍保留全局消息通道（改判 / 补签 / 撤销结果 / 失败原因）。
- 新增 `CardGesturesTest` 6 例（含「连续六次左滑回到原面」「负数圈数奇偶」）；变异对照（方向被忽略＝修复前行为）转红。门禁 54 套件 / 582 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。
- 件 [dist/ciyi-1.20.3-dev.apk](dist/ciyi-1.20.3-dev.apk)：10,471,802 字节，SHA-256 `2310ede0e1986114ca7ab71e667d1cbe96b839a100243ab5912bced6a30300e9`；50／1.20.3、无 `INTERNET`；DB v10/schema9 不变。设备：49→50 覆盖安装逐表逻辑全等；**手势四条真机断言通过**（正面右滑开抽屉且不翻面、左滑进背面、再左滑回正面、背面右滑回正面不开抽屉），首卡说明恰好出现一次，词头区两行排版在 dump 可见。**背面提交行程的 A/B 数字记 not-run**：六次不同距离的 fling 在正反面都没推进页面（该会话是续读恢复的，很可能已在队尾），所以这条只有结构性证据，不宣称已量化改善。见 [自测报告 §56](docs/自测报告.md#56-1203-卡面手势跟手右滑分层与背面行程2026-11-25round-119)。

## 1.20.2 (49) — 2026-11-25

- **刷卡页与拼写页共用同一条顶栏**：单行 `[菜单][刷卡|拼写][库名][搜索/统计/导入]`，下面一条 2 dp 细进度轨（按你的裁定：不写数字，**点轨道弹出「进度」详情对话框**——刷卡给词库进度/今日目标与已学/连续与最长/待复习四行，拼写给本轮位置/本组首次拼对/不计入每日目标）。删掉刷卡页原来的两行头部与拼写页自己的粗进度条。
- 拼写页顶栏的「选项」文字按钮与其对话框撤掉，四个开关（显示单词长度 / 提示首字母 / 拼对后自动下一词 / 拼错后需重新拼对）**搬进抽屉新增的「拼写」段**，与每日目标、挑战同构。
- 分数与文案抽成纯函数 `core/TopBarInfo.kt`（夹进 0..1、空库不除零、目标缺失有降级行）。新增 `TopBarInfoTest` 5 例；变异对照（去掉分数夹取）转红、还原复绿。
- 设备腿抓到并修掉我自己引入的问题：库名不封顶宽度，拼写页标签更长会把右侧三个图标推位 ⇒ 同一槽位在两种模式坐标不同。现库名 `widthIn(max=110.dp)` + 省略号，拼写页标签只显示库名；复跑后 7 个槽位逐位相同。横屏复查通过（栏单行、词头盒完整在视口内）。
- 门禁 53 套件 / 576 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。件 [dist/ciyi-1.20.2-dev.apk](dist/ciyi-1.20.2-dev.apk)：10,471,798 字节，SHA-256 `7ef61d7442a4b09944393b936f440133a1251b7a0e2e1a61c5afa77c55aa4610`；49／1.20.2、无 `INTERNET`；DB v10/schema9 不变。设备停在 1.20.2，数据按 WAL 口径（prefs raw + 逐表逻辑全等）还原回基线。见 [自测报告 §55](docs/自测报告.md#55-1202-统一顶栏与拼写设置入抽屉2026-11-25round-118)。

## 1.20.1 (48) — 2026-11-24

- 按你的裁定加**挑战达成一次性恭喜弹窗**：达成时弹一次「挑战达成」对话框，给天数窗口、实际学到的不同单词数、目标与达成日期，按钮「知道了」；不通知、不音效、不自动续期提示、无分享，措辞不催不比较。**口径改写**：从「挑战/里程碑不弹窗」改为「除挑战达成的一次性恭喜外不弹窗」（README 与使用说明同步）。
- 一次性怎么保证：身份 = `起始日/天数/目标词数` 三元组，恭喜过就记进本机偏好 `challenge_congrats_seen`（有意不进备份，与其他挑战口径一致）；同一份挑战之后不再打扰，换了窗口或目标算新挑战、可以再恭喜一次。判定抽成纯函数 `core/Congratulations.kt`。
- 新增 `CongratulationsTest` 6 例；变异对照（去掉「与上次相同」判定 → 每次都弹）转红、还原复绿。门禁 52 套件 / 571 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。
- 件 [dist/ciyi-1.20.1-dev.apk](dist/ciyi-1.20.1-dev.apk)：10,471,802 字节，SHA-256 `8fde3ad8818056818864c699a8604d35a5cbe3abf4f58220dc02954947ed10e7`；48／1.20.1、无 `INTERNET`；DB v10/schema9 不变。**真机弹窗记 not-run**：想用预置 prefs 绕开不稳的 Compose Switch，但 `install -r` 会因挂件回调把进程拉起并缓存 SharedPreferences，改文件被缓存绕过（工装坑两条：SharedPreferences 根元素是 `<map>` 不是 `<root>`）。语义由用例 + 变异对照承担，达成读数的设备侧在 §40 已有证据。见 [自测报告 §54](docs/自测报告.md#54-1201-挑战达成一次性恭喜弹窗2026-11-24round-117)。

## 1.20.0 (47) — 2026-11-24

- 按你的裁定新增抽屉设置项 **重现强度**（`按张数` 默认 / `按分钟`）：分钟档取 FSRS 官方默认 learning 步长——生词 1 分钟、模糊 10 分钟、熟词不重现；判坏只记一个到点时刻，翻页时把已到点的排到当前张之后。默认档逐字沿用现有 `RepeatPlan`（`RepeatPlanTest` 9 例原样全绿即为「行为零变化」的证据）。
- 语义边界写明：时间档**只活在本会话**（单调时钟），重建队列或撤销那次评分即作废，改判成熟词也作废——不跨重启伪造「你还没练够」。新键 `repeat_mode` 进 prefs 与备份 settings JSON，缺键按 COUNTS 回填；DB 仍 v10、备份仍 schema 9。
- 新增 `TimedRepeatTest` 5 例（步长映射 / 到点时刻 / 边界含等号 / 刷后剩余 / 按词作废）；变异对照（`due` 改成严格小于）2 条转红、还原复绿。门禁 51 套件 / 565 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。
- 件 [dist/ciyi-1.20.0-dev.apk](dist/ciyi-1.20.0-dev.apk)：10,471,802 字节，SHA-256 `00241a8dc7f3b742a1d131504a5ed75c6eeb2bc7a1d8a1a1e5f4a81b5be25780`；47／1.20.0、无 `INTERNET`。设备：46→47 覆盖安装 prefs 不变 + 除 study_resume 外逐表逻辑全等（WAL 时代口径）；「重现强度」控件与两档副标题切换实测通过；**分钟档的实际重现未做真机观察**（需上滑提交 + 等 60 秒 + 翻页，手势腿不稳），记 not-run。见 [自测报告 §53](docs/自测报告.md#53-1200-重现强度可配置档2026-11-24round-116)。

## 1.19.13 (46) — 2026-11-24

- **开 WAL**（`DbHelper` init `setWriteAheadLoggingEnabled(true)`，旧库首开时转换、持久生效）：读连接不再被写事务阻塞，挂件刷新与统计页不再等恢复备份那种长事务。两个代价均已处理：多条查询一致性改靠 1.19.11/1.19.12 铺好的 `readSnapshot`（WAL 下 Android 启用读连接池，顺序不能反）；设备工装还原主库后清 `-wal`/`-shm`，新增 checkpoint/journalMode helper。
- **核验口径变化**：切 WAL 会重写库文件头，跨 journal-mode 的「升级不丢数据」不能比 raw 字节，改为 prefs raw 相等 + 逐表逻辑全等。真机腿：升级后 `journal_mode=wal` 且旁文件在场；重命名写入走 -wal、checkpoint 后进主库；清旁文件还原后字节回基线。
- 门禁 50 套件 / 560 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行（WAL 属 Android 侧行为，不新增 JVM 假用例）。件 [dist/ciyi-1.19.13-dev.apk](dist/ciyi-1.19.13-dev.apk)：10,471,798 字节，SHA-256 `ab10e7fa2bd47c700a6cd0069c9f9a8f506aee4706e0e15196186c15d1ba0559`；46／1.19.13、无 `INTERNET`；DB v10/schema9 不变。not-run：读并发延迟未测数字、WAL 模式 apkg 只读打开、降级装回旧 APK。见 [自测报告 §52](docs/自测报告.md#52-11913-开-wal读不再被写事务阻塞2026-11-24round-115)。

## 1.19.12 (45) — 2026-11-24

- 统计报告收进只读快照：`StatisticsStore.report` 的多条查询（识词/专项/拼写/到期集合/覆盖/累计）以前各自执行，锁外写入（如逐包导入）能插进中间拼出半份报告；现在整体包进 `readSnapshot`（Android 侧 NonExclusive 事务），参数校验抛错也会释放快照。
- 新增 `StatisticsSnapshotTest` 2 例：真 SQL 夹具记录每次查询时的快照深度，断言全部 >0 且结束归零；非法参数抛错后深度仍 0。变异对照（去包装）只打红对应那条。门禁 50 套件 / 560 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。
- 件 [dist/ciyi-1.19.12-dev.apk](dist/ciyi-1.19.12-dev.apk)：10,471,802 字节，SHA-256 `068b30ad927abc21795c6adc06706f8b4145b33d2cf98b5da148530533b65841`；45／1.19.12、无 `INTERNET`；DB v10/schema9 不变。覆盖安装 44→45 字节不变；统计页 UI 无变化，真机另跑腿记 not-run。夹具坑：统计类夹具必须带 MigrationV2（否则 no such table: banks）。见 [自测报告 §51](docs/自测报告.md#51-11912-统计报告收进只读快照2026-11-24round-114)。

## 1.19.11 (44) — 2026-11-24

- 词库包导出收进只读快照：旧 `exportPack` 两条查询各自执行、中间无快照，评分/导入插进来会导出「库信息取自 t1、词行取自 t2」的拼盘；VM 侧也没进 `markMutex`（备份导出在、它不在）。现在 `JournalDatabase.readSnapshot` + Android 侧 `beginTransactionNonExclusive`，取数抽成 `PackExportStore`，VM 补锁。
- 顺带修掉潜伏崩溃：旧写法把 cursor 的 NULL 塞进 `PackRow` 非空字段，`PackExchange.row` 一 `replace` 就抛，用户只见「导出失败，请重试」；现在文本列兜空串、tier 缺失兜 2。变异对照（NULL 直传）4 条用例全红，证明旧路径在任何空字段上都会炸。
- 新增 `PackExportStoreTest` 4 例（同一快照 / 包往返库信息与词序 / NULL 兜底 / 缺库默认值）；变异对照 A（去快照包装）只打红对应那条。门禁 49 套件 / 558 用例 0 失败、`w:`／`e:` 均 0、76/76 实执行。件 [dist/ciyi-1.19.11-dev.apk](dist/ciyi-1.19.11-dev.apk)：10,471,802 字节，SHA-256 `d280e1203ee30230c83bfc3fa4fd9f970d5489b4f748c8259634149d4f7a4f70`；44／1.19.11、无 `INTERNET`；DB v10/schema9 不变。覆盖安装 43→44 字节不变；导出到文件的真机往返记 not-run（SAF 创建文档流无既有配方）。
- **环境事故已处置**：C 盘满（剩 316MB）导致模拟器 FATAL 起不来；经你批准把 AVD 迁到 `<apps>\android-avd`（复制后流式哈希校验 8 个大文件全等、启动成功且 prefs/db 仍在基线，才删 C 盘源），C 盘回到 4.6GB。两个新坑入册：shell `printf` 会把路径里的 `\a` 转义成响铃；`setx` 经 `cmd /c` 会把引号存进注册表值。见 [自测报告 §50](docs/自测报告.md#50-11911-词库包导出收进只读快照2026-11-24round-113)。

## 1.19.10 (43) — 2026-11-24

- 修掉一条我自己上一轮误判为「无可达路径」的缺陷：1.19.6 的两级阶梯正好把它开出来了——**曾撤销 → 改判改回来 → 撤一级恢复成已撤销 → 再撤一次**时，`undo()` 撞上「已撤销就早退」，**静默吃掉一份凭据还提示「已撤销」**，库里一行没动，用户白丢一步撤销额度。
- 现在改为**明确拒绝**：审计尾条目是 `undoCorrection`（回档留下的痕迹）时抛错「这条记录已经撤销过，没有可再撤的评分」；尾条目是 `undo` 的仍视为同一次撤销的重试，保持既有幂等无害。拒绝发生在事务内，凭据随回滚留在栈里，交给 1.17 就有的抽屉「放弃这条撤销」逃生口；VM 沿用既有 `undoError` 通道，无新 UI。
- 新增用例 `undoingARestoredRevokedRecordIsRejectedInsteadOfEatingAStep`；变异对照（摘掉守卫）转红、还原复绿。门禁 48 套件 / 554 用例 0 失败、76/76 实执行。**`^w:` 门禁本轮真抓到东西**：第一趟带 2 条 Kotlin 警告（`optString(name, null)` 的 `Nothing?` 类型不匹配），改 `opt(...) as? String` 后重跑归零、件重出。
- 件 [dist/ciyi-1.19.10-dev.apk](dist/ciyi-1.19.10-dev.apk)：10,471,798 字节，SHA-256 `deba0043113ac3146a3726f6f05d41a2c48a26966b6653a7e21424bda582feee`；43／1.19.10、无 `INTERNET`；DB v10/schema9 不变。设备：42→43 覆盖安装 db/prefs 逐字节不变；顺带记下两条量具事实——**模拟器冷启动本身会让 db 漂移（prefs 不变），所以「安装前后字节相同」的断言必须在还原基线后紧接着做**；`^w:` 要逐条读原文，构建成功不等于零警告。真机阶梯路径记 not-run（需上滑提交与抽屉撤销交错，手势腿昂贵）。见 [自测报告 §49](docs/自测报告.md#49-11910-撤销撞上已撤销记录改为明确拒绝2026-11-24round-112)。

## 1.19.9 (42) — 2026-11-24

- 复习队列与排期读数一致性只读审计（取词条件、额度口径、队列去重、改判/撤销后的卡片、到期预览、切库与核心词范围六组配对）。确证 1 条：**`state>0` 却 `due_at<=0` 的行**——队列与徽标按 `due_at<=now` 取词于是算「已到期」，7 天到期预览却因为 `due_at>0` 的前置条件让它不进任何桶，同屏能看到「待复习 1 · 未来 7 天合计 0」。唯一入口是恢复备份时 `due_at` 缺键默认 0 且照收（正常刷词每次都写 `at + Δ`，造不出这种行）。
- 修复：新增纯函数 [core/ScheduleRows.kt](app/src/main/java/com/ciyi/app/core/ScheduleRows.kt) 识别并在**落库前补成真实到期时刻**（优先用 `last_review_at`，本来就是过去；没有才用本次导入时刻），正常行原样通过。两个方向被明确否掉：不改预览侧把无排期的词也算进今天（那等于给它承诺日期，且既有预览用例故意锁了反面语义），也不拒绝这种备份（老库里可能本来就有这种行，拒收会让用户旧数据恢复不了，违反「升级保数据」）。
- 新增 7 例：`ScheduleRowsTest` 5 例（形状识别 / 正常行不动 / 优先上次复习 / 兜底导入时刻 / 修补后必然不再是无排期行，含负数极端值）；`StatisticsStoreTest` 2 例成对——一条只做缺陷取证（队列数到 1、预览桶合计 0），一条证修复后两侧一致。变异对照（`repairedDueAt` 改回原样返回）4 条转红、还原复绿。
- 顺手证否一条疑点：「撤销后卡面仍留着档位标记」不成立，提示文案在 `submitted==null` 时回到「上滑记为 X」的未记分形态。
- 门禁 48 套件 / 553 用例 0 失败、`^w:`／`^e:` 均 0、76/76 实执行。件 [dist/ciyi-1.19.9-dev.apk](dist/ciyi-1.19.9-dev.apk)：10,471,802 字节，SHA-256 `35e24bab42109bf2bcff2b1418dc72aa5ec4f7c056f7b99951c272126c287262`；42／1.19.9、无 `INTERNET`；DB v10/schema9 不变。**设备取证记 not-run**：畸形备份夹具已造好并按 `canonical` 重算校验和（输入侧自检通过），但恢复腿停在 SAF 目录导航（`Show roots` 在本机非唯一命中），不再往里烧趟次；语义由上述对偶用例 + 变异对照承担。夹具已删、Downloads 回基线，启动导致的数据漂移已按字节还原。见 [自测报告 §48](docs/自测报告.md#48-1199-复习队列与排期读数一致性2026-11-24round-111)。

## 1.19.8 (41) — 2026-11-24

- 挂件刷新并发缺陷：`CiyiWidget.updateAll` 每次调用起一条裸线程，而它在评分提交、切库、改设置三处被调用——**每提交一张卡就起一个线程**，先起的那次读库早、落地晚会把较新的读数盖掉（桌面退回旧数字），并做重复渲染；广播 `onUpdate` 自己起的线程是第三个并发源。
- 修复：并发收敛抽成状态机 [core/RefreshCoalescer.kt](app/src/main/java/com/ciyi/app/core/RefreshCoalescer.kt)（`request` 只在无人持有时放行，否则并成一次补跑；`finish` 决定是否续跑并清标记），挂件改走**单线程 daemon 队列 + 合并**，渲染异常 `Log.w` 兜住不让队列卡死；广播路径交出队列后立即结束，摆放首帧仍由配置页同步渲染。
- 新增 `RefreshCoalescerTest` 4 例（首次放行 / 第二次并入 / 无排队时释放 / 连来 5 次只渲染 2 轮）；变异对照（`finish` 永不放补跑）2 条转红、还原复绿。刻意不测「排队标记不清」那种变异——它会让测试里的 `while (finish())` 死循环。
- 门禁 47 套件 / 546 用例 0 失败、`^w:`／`^e:` 均 0、76/76 实执行。件 [dist/ciyi-1.19.8-dev.apk](dist/ciyi-1.19.8-dev.apk)：10,471,798 字节，SHA-256 `0fbb19960671607e4f4d6c2112bb659034a646d7b8f193391a7a4a02b7356f4d`；41／1.19.8、无 `INTERNET`；DB v10/schema9 不变。设备（这台机器确实摆着挂件）：40→41 覆盖安装 db/prefs 字节不变；桌面 `待复习 120 · 今日已复习 0` → 应用内切库后经新队列变为 `待复习 95 · 今日已复习 0`；并发覆盖本身无法在设备上精确构造，记 not-run 由状态机用例承担。见 [自测报告 §47](docs/自测报告.md#47-1198-挂件刷新收敛到单线程队列2026-11-24round-110)。

## 1.19.7 (40) — 2026-11-24

- 并发写与事务边界只读审计（写入路径 × 线程/锁/事务归属，带 `file:line`）。底座事实：全进程单 `SQLiteOpenHelper` + `journal_mode=delete`，Android 连接池把协程、挂件线程与主线程**串行化**，撕裂读在本进程内不可能；备份是逻辑 JSON dump + tmp/fsync/rename，不复制 `.db`。
- 审计给的 3 条 DEFECT 里**两条复核为假阳性、明确不修**：`importPack` 只追加 `bank_words.ord`（既有行不动）且续读状态存的是逐张卡的 word id 而非 ord 下标；卡片夹的「判默认夹 + 删行」本来就在同一事务里，不会有孤儿归属。
- 真缺陷 2 条已修：**补签**——准入判定原来读点按钮那一刻的内存快照、写入又在 `markMutex` 之外，名额只剩 1 次时连点两次会各自看到「还剩 1 次」而**花超月额度**，面板还可能被后写的旧视图刷回去；现判定抽成纯函数 `core/MakeupGuard.kt`（含五种拒绝文案），改为在锁内先现读视图再判定再写入再重算，取消补签同样进锁。**续读恢复**——状态行在锁内取、卡对应的词行与已提交档位在锁外取，会拼出「卡列表来自 t1、档位来自 t2」的自相矛盾视图；现整段收进同一次 `markMutex`。
- 门禁 46 套件 / 542 用例（+9 `MakeupGuardTest`）0 失败、`^w:`／`^e:` 均 0、76/76 任务实执行；变异对照（摘掉月度名额那一支）转红、还原复绿。VM 侧「进锁 + 现读判定」是接线，非 Robolectric 不可 JVM 直测，由走查与设备冒烟把关。件 [dist/ciyi-1.19.7-dev.apk](dist/ciyi-1.19.7-dev.apk)：10,471,798 字节，SHA-256 `77b3a5fcf43c0312c3299098056b860ff4eae230b60b8728e91dc67292fb2c3c`；40／1.19.7、无 `INTERNET`；DB v10/schema9 不变。设备：39→40 覆盖安装 db/prefs 字节不变、抽屉补签段仍在，收场回基线；**连点双花的竞态记 not-run**（设备点击天然串行，无法确定性构造），由用例的旧视图对照与结构性进锁把关。见 [自测报告 §46](docs/自测报告.md#46-1197-并发写与事务边界审计与两处修复2026-11-24round-109)。

## 1.19.6 (39) — 2026-11-23

- 撤销 / 改判 / 重置链路只读审计（五种写入动作 × 落表集合、事务边界、内存态、凭据归属，带 `file:line`）：判出 2 项确证缺陷、1 项无可达路径的 UNKNOWN、6 项有意设计。
- **D1 改判后的「撤销」不再整条撤销**：此前点撤销会删掉 `review_log` 行、把进度退回那次评分之前，今日词数、连续天数、累计学习词数一起回退——而提示写的是「已更正原记录（撤销）」。现在撤销只看审计尾条目：最近一次动作是改判就只回到改判前那一档（记录仍有效），再撤一次才是整条撤销。新增纯函数 `core/UndoPlan.kt` 承载该判定；回档后把同一份凭据放回栈顶，两级阶梯都在同事务内。
- **D2 同档重复提交不再挪动撤销目标**：`mark()` 档位没变时一行都不写，却仍发一份凭据并搬到栈顶，导致「撤销上一次标记」打到很久之前那条记录上。现在 `markEntry` 报告「写没写」，`saveStudy` 只给真写过的标记发凭据。
- UI 侧：撤回改判时不再把该卡从「已提交」里删掉，档位改回去，提示改为「已撤回改判，「X」回到生词」；整条撤销的文案与行为不变。
- 门禁 45 套件 / 533 用例（+6）0 失败、`^w:`／`^e:` 均 0、76/76 任务实执行；两趟变异对照（判定恒为整条撤销 → 5 条转红；同档分支谎报已写 → 只打红 D2 那条）。既有 `StatisticsStoreTest` 那条「改判后撤销即整条撤销」的期望按两级阶梯改写并加宽。件 [dist/ciyi-1.19.6-dev.apk](dist/ciyi-1.19.6-dev.apk)：10,471,802 字节，SHA-256 `a34449b37bb8d901788db7ed97a7bf6c7654a696e22ef249f9653f58e3dff95d`；39／1.19.6、无 `INTERNET`；DB v10/schema9 不变。见 [自测报告 §45](docs/自测报告.md#45-1196-撤销与改判链路两处修复2026-11-23round-108)。

## 1.19.5 (38) — 2026-11-23

- 新开统计口径一致性只读审计（12 个计数 × 数据源/日切/去重键/`revoked`/词库范围/事件类型六维，逐条 `file:line`）：7 项差异属有意设计、2 项待产品口径、**3 项确证缺陷**，本版全部关闭。
- **① 挑战不再逐日求和**：`Challenge.learned` 改取窗口内词 id **并集**，与「不同单词」文案及里程碑并集口径一致（此前同词跨天重复计入，可出现「挑战 350/300」压过「累计 280 个不同单词」的矛盾读数）。
- **② 日切跟随分界档**：新增 `DailyGoal.todayStart(now, boundaryHour)`，挂件「今日已复习」与每日新词/复习上限扣减不再硬编码本地零点；分界设 4 点时凌晨学习不再被两套口径分到不同的一天，改档时一并重推挂件。顺带删除无调用者的 `totalReviewedToday()`。
- **③ 目标侧补 `at <= now` 上界**：`wordIdsByDay` / `activeSecondsByDay` 与统计页一样不把未来时刻的记录算进今天（跨设备合并备份会原样保留备份里的 `at`）；仓储包装的 `untilAt` 无默认值，生产侧必须显式传 `now`。
- 单一口径源：新增 `DailyGoalStore.wordIdsByDay`，词数视图由它派生，目标与挑战共用同一次读数。新增 5 条 JVM 用例；三趟变异对照（改回求和 / 分别去掉两条 SQL 的上界 / `todayStart` 忽略分界档）各自只打红对应用例。
- 门禁 44 套件 / 527 用例 0 失败、`w:` 0。[ciyi-1.19.5-dev.apk](dist/ciyi-1.19.5-dev.apk)：10,455,414 字节，SHA-256 `5d47b2809bc94c70636fb04ac08dc543b70c5de2cc5cf4d2236b1cc3551814ed`；38／1.19.5、无 `INTERNET`；DB v10/schema9 不变。设备：覆盖安装 37→38 数据字节不变，刷词条/统计页今日/SQL 三件仪器一致，收场回基线；本机基线无未来时刻记录、近 30 天也无跨天重复（两条负结果），里程碑 UI 对照记 not-run。见 [自测报告 §44](docs/自测报告.md#44-1195-修统计口径一致性2026-11-23round-107)。

## 1.19.4 (37) — 2026-11-23

- 关闭 1.19.3 审计留下的三个确证缺陷：**②** `confirmPack` 多包导入改逐包 `runCatching`——一个包失败不回滚已成功的、`packing` 必复位不再卡死、失败包名进 message；**③** `WordImporter.skipped` 现计入去重丢弃的行数（与 Apkg 一致，UI「跳过 N」不再低估）；**⑤** `BackupCodec` 拒绝空/空白 headword 的 lexicon 行（此前会漏到下游抛 Kotlin 英文异常）。
- 新增 `duplicateWordsCountedInSkipped`、`blankHeadwordLexiconRowIsRejected` 用例；变异对照（skipped 不减去重）转红、还原复绿。至此 §42 的 5 个真缺陷全部关闭。
- 门禁 44 套件 / 522 用例 0 失败、`w:` 0。[ciyi-1.19.4-dev.apk](dist/ciyi-1.19.4-dev.apk)：10,455,414 字节，SHA-256 `b0d8ff45c40ad7a0e02cb910fa72e40d9a3679eebc5f546d0b4b4965e55368c7`；37／1.19.4、无 `INTERNET`；DB v10/schema9 不变。②③⑤ 无 UI 变化，设备证据 not-run（JVM+变异把关）。见 [自测报告 §43](docs/自测报告.md#43-1194-修复-confirmpack-skipped-空-headword2026-11-23round-106)。

## 1.19.3 (36) — 2026-11-23

- 导入/恢复数据路径边界健壮性审计（只读、带 file:line）：确认 schemaVersion/sha256/缺表/空文件/畸形 CSV/gzip 炸弹/降级等**已覆盖**（负结果）；确证 5 个真缺陷。
- 本版修最严重两项：**④** 备份 banks/lexicon 的 id 重复会**静默错挂 progress/事件**（数据损坏）→ `BackupCodec.parse` 新增「id 正整数且唯一」校验，重复即拒绝，新增 `duplicateLexiconOrBankIdsAreRejected` 用例；**①** 导入/词库包读取无字节上限 → 大 zip/apkg 或 zip 炸弹 OOM，改走 `BackupReading.read`（复用 128/64MB 上限），TooLarge 映射成中文提示。变异对照（去唯一性）用例转红、还原全绿。
- ②（confirmPack 半提交+packing 卡死）、③（skipped 漏计去重）、⑤（空 headword 英文异常外泄）留 1.19.4。设备证据记 not-run（两处均为校验/接线、无 UI 变化，由 JVM+变异对照把关）。
- 门禁 44 套件 / 520 用例 0 失败、`w:` 0。[ciyi-1.19.3-dev.apk](dist/ciyi-1.19.3-dev.apk)：10,455,414 字节，SHA-256 `55937a42595b8967504d411686424280ef5daef54b5e866fc7c5ae535e267683`；36／1.19.3、无 `INTERNET`；DB v10/schema9 不变。见 [自测报告 §42](docs/自测报告.md#42-1193-导入恢复边界健壮性审计与两处修复2026-11-23round-105)。

## 1.19.2 (35) — 2026-11-22

- 无障碍审计：静态扫全 UI 图标型可点元素的 contentDescription 覆盖——`IconTap`（10，label 必填且自带 semantics）、裸 `clickable`（20，多含文字子节点会被朗读）、`Icon`（40，均在带标签父容器）、`Image`（0）。结论是**覆盖整体良好**，唯一真缺口为抽屉词库行的重命名/删除图标 Box 无标签。
- 补齐：给这两个 Box 加 `contentDescription = "重命名词库 ${bank.name}"` / `"删除词库 ${bank.name}"`（动词+对象+词库名，与 IconTap 风格一致），不改视觉与点击。设备 dump 确认 4 条新 content-desc 已进无障碍树。真机 TalkBack 播报记 not-run。
- 门禁 44 套件 / 519 用例 0 失败、`w:` 0（无新用例，a11y 标签非 JVM 可测）。[ciyi-1.19.2-dev.apk](dist/ciyi-1.19.2-dev.apk)：10,455,414 字节，SHA-256 `d42757111152e19e11847890ebb8c108431d5f9408ca2a1e0d3f016aef471d9b`；35／1.19.2、无 `INTERNET`；DB v10/schema9 不变。覆盖安装 34→35 数据不变，收场回基线。见 [自测报告 §41](docs/自测报告.md#41-1192-无障碍-contentdescription-覆盖审计与补齐2026-11-22round-104)。

## 1.19.1 (34) — 2026-11-22

- 统计页新增**挑战徽章**：仅在个人挑战开启时、统计页末尾固定追加一张只读卡（累计 learned/target、进行中/已达成/已结束、窗口与「不影响打卡与连续天数」说明）；未开启用户看不到该卡、零打扰。
- 刻意**不进可自定义模块系统**（加 `StatisticsModule.CHALLENGE` 会牵动里程碑 legacy 测试的多处硬编码断言，脆且贵），改为条件追加 item；卡片是 `Challenge.Progress` 的纯渲染，无新逻辑。
- 门禁 44 套件 / 519 用例 0 失败、`w:` 0（无新增用例，逻辑复用 ChallengeTest；开发中间趟增量、出货趟 rerun）。[ciyi-1.19.1-dev.apk](dist/ciyi-1.19.1-dev.apk)：10,455,414 字节，SHA-256 `74569ff84ad6c7675467b8799cfd37b3ad8a838847f7d229ee1c5c9c5ca88497`；34／1.19.1、无 `INTERNET`；DB v10/schema9 不变。设备：统计页正常、未开启时挑战卡正确缺席、覆盖安装 33→34 数据不变；开启态在场记 not-run（依赖挑战开关设备交互，1.19.0 已记 not-run）。见 [自测报告 §40](docs/自测报告.md#40-1191-统计页挑战徽章2026-11-22round-103)。

## 1.19.0 (33) — 2026-11-22

- 新增**个人挑战**（opt-in）：抽屉「个人挑战」开关开启后，自定「N 天窗口内累计学 M 个不同单词」（默认 30 天 / 300 词，档位 7/14/30/60/90 天、100/300/500/1000/2000 词）。达成/进行中/过期只在抽屉一行读数显示——**不弹窗、不通知、无排行榜/虚拟币/等级**。
- 与现有口径**正交、不干扰**：进度只从每日目标同一份去重 counts 旁路计算，不写 `streak_makeups`、不动 `policySinceDay`、不改打卡/连续天数判定；起始日 `challenge_start_day` 仿打卡口径生效日**只在本机、不进备份**。
- 核心是纯函数 [core/Challenge.kt](app/src/main/java/com/ciyi/app/core/Challenge.kt)（窗口含端点、过期=超截止且未达），新增 ChallengeTest 9 用例；变异对照（去掉窗口上界）转红、还原复绿。设置三键进 prefs/完整备份/自动快照与导入回退，**BackupCodec 与 schema 不变**（settings 整体入 payload、键序无关 sha）。
- 分层调度取证收尾：**重现卡/到期卡去重不成立**（`shownWordIds` 已过滤）、**算法感知间隔无证据支持改动**，均不改；更深的分层需产品参数再议。
- 门禁 **44 套件 / 519 用例（510+9）0 失败**、`w:` 0（出货趟 `--rerun-tasks`，开发中间趟增量）。[ciyi-1.19.0-dev.apk](dist/ciyi-1.19.0-dev.apk)：10,455,414 字节，SHA-256 `994f534b6d2d3204ea11d4c939d44bdf61710bc0ac8b1ac07e5e3744f3652a6f`；`aapt2` 回读 33／1.19.0、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。设备证据：挑战段渲染确认、开启前后既有抽屉文字一字不丢；开关切换的设备交互因 Compose Switch 不进无障碍树记 not-run（持久化路径与既有 SettingSwitch 同构、由代码+JVM 覆盖）；统计页挑战徽章本版未做。收场回基线 prefs `8867898e…`/db `4b59e505…`。见 [自测报告 §39](docs/自测报告.md#39-1190-挑战玩法2026-11-22round-102)。

## 1.18.6 (32) — 2026-11-21

- 分层调度第一切片（行为保持的重构＋补测试，不改学习语义）：把刷词流「生词/模糊短期重现」的决策逻辑从 `MainViewModel.syncRepeat` 抽成纯函数 [core/RepeatPlan.kt](app/src/main/java/com/ciyi/app/core/RepeatPlan.kt)（shouldInsert/shouldRemove/insertIndex/staleIndices），`syncRepeat` 改调用它、行为逐字保留；新增 RepeatPlanTest 9 用例。不碰 progress 写回／scope／study_resume／每日上限／配比／FSRS/SM-2 参数／备份／权限。
- 门禁 **43 套件 / 510 用例（501+9）0 失败**、`w:` 0；变异对照（去掉 insertIndex 的 clamp）使用例转红、还原复绿，证明新用例有效。
- [ciyi-1.18.6-dev.apk](dist/ciyi-1.18.6-dev.apk)：10,455,414 字节，SHA-256 `dc1beda783f09617104841eb6ded567124ce6cb7ff047e4291ad0a6574a4f7a8`；`aapt2` 回读 32／1.18.6、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。无 UI／语义变化，设备回归记 not-needed（JVM 把关），仅验覆盖安装 31→32 数据逐字节不变。
- 测绘确认「本轮巩固」已有雏形（按张数重现：生词 3/模糊 8）；算法感知间隔（FSRS 用分钟还是张数）与重现卡去重留待下一切片，前者带推荐给用户定。见 [自测报告 §38](docs/自测报告.md#38-1186-分层调度第一切片重现决策抽纯函数补测试2026-11-21round-100101)。

## 1.18.5 (31) — 2026-11-21

- 对话框家族横屏收尾：`TemplateDialog` 与 `PersonalContentConflictDialog` 加入同一套横屏加宽（容器 880→1540 px）；后者并把主题默认 24.sp 标题统一到家族一致的 17.sp Medium（此前唯一 outlier，2.08× 折两行吃高度）。至此七个对话框正文全部有滚动护栏、六处横屏加宽。
- TemplateDialog 2.08× 横屏实测视口 **268→440 px**、读全所需滚动 **17→14 帧**；1.0× 竖屏分支不变。PersonalContentConflictDialog 冲突路径已用自建冲突夹具补测（标题单行、列表可滚、只预览不合并）；l208 列表视口 181 px 偏挤记为已知限制。
- [ciyi-1.18.5-dev.apk](dist/ciyi-1.18.5-dev.apk)：10,455,414 字节，SHA-256 `0ed39809cdb6565bbb0e48596e5b78b9f0de96c75220e67cf35cb165a6fe23ea`；`aapt2` 回读 31／1.18.5、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。门禁两腿 42 套件 / 501 用例 0 失败、`w:` 0。覆盖安装 30→31 前后 db／prefs 逐字节不变；收场回基线（db `4b59e505…` / prefs `8867898e…`、16 表 27,626 行、Downloads 全等）。
- 证据与未测见 [自测报告 §37](docs/自测报告.md#37-1185-对话框家族横屏收尾2026-11-21round-99)。对话框大字号/横屏可读性至此收尾，下一步转功能线（分层调度／挑战）或补冲突夹具。

## 1.18.4 (30) — 2026-11-21

- 恢复／导入决策对话框的正文不再被裁：`ConfirmDialog`（替换全部确认）、`ImportDialog`（导入词本）、`PackDialog`（导入词库包）、`RenameDialog` 的正文加 `heightIn(max = 430.dp)` + `verticalScroll` 护栏；前三个另加横屏加宽（`usePlatformDefaultWidth = false` + 自行居中，容器 880→1540 px）。改动只在 [AppRoot.kt](app/src/main/java/com/ciyi/app/ui/AppRoot.kt)，数据层／调度／备份／权限零改动。
- 修掉两个实测真缺陷：① **替换全部确认在 2.08× 横屏把 61 字告知裁掉 3 行**（7 行只剩 4 行、下留白 0、无滚动），缺的正是「修订与笔记将被清空。恢复前会保存本地快照。」；修复后末带由满宽 734 px 的 mid-line 变为 245 px 的句尾「地快照。」，整句静止态可读。② **导入词本预览在 2.08× 把样本英文词挤到 0 宽**（`Row` 先量无 weight 的释义吃满整行），行高被撑到上千 px，把「词本名称」输入框与页脚顶出裁剪区（中段约 1000 px 空白）；样本改上下堆叠后两词各有真实宽度（361／347 px），输入框与页脚在竖屏静止态可见、横屏滚到底可见。
- 回归：1.0× 竖屏与 2.08× 竖屏的确认框读数与 1.18.3 逐字相同（无回归）；1.0× 横屏确认框加宽后 3 行→2 行放全（有意改善）；导入预览 1.0× 不变。每档 `DURABLE 15`，只取消不确认不导入。证据与差值见 [自测报告 §36](docs/自测报告.md#36-1184-决策对话框正文可滚动与横屏加宽2026-11-21round-9698)。
- [ciyi-1.18.4-dev.apk](dist/ciyi-1.18.4-dev.apk)：10,455,414 字节，SHA-256 `664e6747b7e9bc9fce3b2d3e7c49167aa0b2e1661b20a8bdc81bcc4026739e8f`；`aapt2` 回读 `versionCode 30 / versionName 1.18.4`，权限仍三条、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。门禁两腿分取：`--rerun-tasks` 测试腿 26 任务全执行、42 套件 / 501 用例 0 失败，`build-apk.sh` 腿 76 任务，两腿 `w:`／`e:` 均 0。覆盖安装 29→30 前后 db／prefs 逐字节不变；收场回到本轮开工前基线（db `4b59e505…` / prefs `8867898e…`、16 表 27,626 行、Downloads 全等）。
- 未测：`PersonalContentConflictDialog`（需冲突夹具）、`PackDialog` 多包溢出样本、`RenameDialog` 键盘弹起态、真机／浅色／其他字号／TalkBack、真正执行替换或导入后的排版。已知代价：三个决策对话框在 1.0× 横屏也变宽、导入样本改上下堆叠（1.0× 竖屏行布局随之改变），均为有意改善。

## 1.18.3 (29) — 2026-11-21

- 「从备份恢复」预览在横屏与大字号下可用化，改动只在 [AppRoot.kt](app/src/main/java/com/ciyi/app/ui/AppRoot.kt) 的 `RestoreDialog`：横屏改用 `DialogProperties(usePlatformDefaultWidth = false)` 并以 `fillMaxWidth().wrapContentSize(Alignment.Center)` 自行居中，对话框容器由 880 px 放宽到 **1540 px**（Material 3 的 560dp 上限绑定）；确认键由 `Row` 改 `FlowRow`，宽度不够时**整颗按钮换行而不是把标签折字**。正文的 `heightIn(max = 430.dp)` 上限一字未动，竖屏分支的 modifier 与 properties 与改前默认值等价。评分语义、排期、撤销、备份与内容数据层零改动。
- 专用 AVD 实测（density 440，四档 1.0×／2.08× × 竖屏／横屏）：**2.08× 横屏正文视口 132 → 440 px**，高度收支逐项对得上（按钮由两排 309 px 回到一排 116 px 让出 193 px，旧布局空着的窗口余量再让出 115 px，132+193+115=440）；末句「2 条个人内容 · 0 个合并冲突」由**只剩句尾「冲突」的 130 px 墨**变成**整行 836 px 墨**（墨点 2367→11334），四边留白 32/25/3/3 全正，到底帧数 14→9、末句首现由第 10 帧提前到第 4 帧。
- **2.08× 竖屏「合并导入」标签不再折字**：TextView 盒高 231→**116 px**，140 与 110 双档墨带均由 2 行变 1 行；三颗按钮改为「取消 + 替换全部 / 合并导入」两排堆叠，主操作在右下角。正文视口仍是 **1183 px = 430.dp 上限**，没有因按钮重排而变矮，末句两行跨度 185 px 仍同屏。竖屏 2.08× 三颗标签净宽约 979 px > 正文 748 px，一排放不下，堆叠是这一档的正确终态。
- 非回归判据带能失败的对照：**1.0× 竖屏几何逐字节相同**（class/bounds/package/scrollable 全等、窗口盒不变、27 节点数不变），文字在归一活计时后也全等，唯一原始差异是界面上活着的「未提交计时 38 分→37 分」；**1.0× 横屏确实变宽**（880→1540 px）但正文视口高 557 px 不变、三颗按钮盒高仍 55 且各一行、末句仍单行完整，属改善而非回归，此处不宣称逐字节不变。同一几何判据拿去比 1.18.2 的 p100 与 l100 判 false，证明断言不是恒真。
- [ciyi-1.18.3-dev.apk](dist/ciyi-1.18.3-dev.apk)：**10,455,414 字节**，SHA-256 `8aa61f0bdb1ab9994dc2076eee4ca87bf668fbe879c3bed9fdc92cef32afcc93`（字节数与 1.18.2 相同纯属巧合，身份只认哈希）。`aapt2 dump badging` 回读 `versionCode 29` / `versionName 1.18.3`；权限仍只有开机自启、动态接收器与通知三条，无 `INTERNET`；DB 仍 v10、备份仍 schema 9、设置键数不变。门禁两腿分取：[gate-tests.log](output/fix94/gate-tests.log) 为 `:app:testDebugUnitTest --rerun-tasks`（26 任务全执行）聚合 **42 套件 / 501 用例，失败 / 错误 / 跳过 0**，[gate-apk.log](output/fix94/gate-apk.log) 为 `bash build-apk.sh`（该腿测试 `UP-TO-DATE`，不作用例读数），两腿 `^w:` 与 `^e:` 均 **0**。改动范围经机械扫描只命中 `AppRoot.kt` 与 `app/build.gradle.kts` 两个文件（[scope94.json](output/fix94/scope94.json)，epoch 阈值对照报 132）。
- 四档各自 `DURABLE 15`，预览后一律点「取消」，`settledHasDialog` 全 false，**未执行任何合并或替换**。收场 [final95.json](output/fix95/final95.json)：DB `4b59e505…` / prefs `8867898e…`（提醒夹具原样）、16 表 **27,626 行**、显示档回基线、`/sdcard/Download` 清单与基线全等、本轮夹具已删；覆盖安装 28→29 前后 db/prefs 逐字节不变。过程、M3 1.4.0 字节码机制依据、仪器教训与未运行项见 [自测报告 §35](docs/自测报告.md#35-1183-恢复预览横屏与大字号按钮落地2026-11-21round-9495)。
- 已知代价与未测：1.0× 横屏对话框变宽后正文单行字数变多；2.08× 竖屏按钮改两排堆叠。真机与其他分辨率／密度、浅色主题、1.0×／2.08× 之外的字号、横屏键盘弹起态、`PersonalContentConflictDialog` 与「替换全部」确认子对话框（本轮未改，仍走平台默认宽度）、真正执行合并／替换后的排版、TalkBack 均未测。

## 1.18.2 (28) — 2026-11-20

- 横屏刷词卡可用化，改动只在 [FeedScreen.kt](app/src/main/java/com/ciyi/app/ui/FeedScreen.kt) 的 `TopBar` 与两个 Face：头部把 tabs 与「词库名 · 今日达标」并成一行（高度现量现用，`onSizeChanged` 量出后当卡面上边距消费），背面评分行移出滚动列并整行铺开，正面改左右双栏不滚动并把词头与音标拆开摆放。竖屏两分支的渲染未变（背面一行未碰，正面头部只换了达标提示的取色写法），并已用 1.18.1 与 1.18.2 两件出货产物做 A/B 实测坐实：竖屏四帧节点树逐字节相同、首个应用文字以下像素差异 0，横屏同法测出 27 万像素差异作为能失败的对照（[自测报告 §33.12](docs/自测报告.md#3312-竖屏-ab-实测1181-与-1182-的节点树与像素2026-11-20round-90)）。评分语义、排期、撤销、备份与内容数据层零改动。
- 专用 AVD 实测（2340×1080）：卡面可用高度按「882 − 头部底」口径 1.0× 512→**647 px**、2.08× 296→**575 px**；2.08× 横屏正面词头从「节点不在无障碍层级」变为自然 201 px 完整（墨带末行 854，裁线以上还剩 28 px，配四条对照），背面三颗评分标签首次同框（此前 1.0× 只剩 19 px 一条、2.08× 任何滚动位置都凑不齐三颗）。竖屏头部与词头、chip 尺寸与 1.18.1 读数逐字相同。
- 主链路：横屏点评分标签一次即暂存、再点取消，含 1.18.1 死区里的 `(940,884)` 那一点；药丸外 `(940,930)` 作为对照什么都不触发。四腿全程 `learning_events` 304→304、`review_log` 173→173。内容不溢出就不挂滚动这条硬要求兑现（可滚动容器数：正面两档与 1.0× 背面各 0、2.08× 背面 2），2.08× 背面栏内拖拽可把词头／音标／例句滚进视口且评分行六次取景一字不差，拖回与静止态逐字节相同。
- 两条负结果如实记账：一条「520 px 上滑不提交＝滚动列吃掉手势」的结论被逐字节还原后的三次重复推翻（2/5 提交，属门限抖动），据此写的自定义 layout modifier 修复**已回滚**，回滚后重建得到与当时首验件逐字节的相同哈希；`verticalArrangement` 在溢出的 `verticalScroll` 列里是死参数（改前改后三份节点树逐字节相同，整帧仅 2,731 像素不同且 2,726 个在状态栏时钟行）。
- 警告返工：首验件 `1e2959bf…` 的门禁日志里有 2 条本轮引入的恒真条件警告（提成 `goalBanner` 后 `progress != null` 在两个头部分支都恒真），按 1.18.1 立下的「`w:` 计数为 0」口径清零——取色提成 `goalColor` 供两处引用，语义不变。重建后在同一台 AVD 上把关键腿重跑一遍：四档八屏的无障碍节点树与首验件**逐字节相同**（另配两条能失败的对照），点按／滚动揭示／提交／墨迹读数一致，故上面所有盒子与像素对两件产物同时成立。
- [ciyi-1.18.2-dev.apk](dist/ciyi-1.18.2-dev.apk)：10,455,414 字节，SHA-256 `666c8ba63c3f74c6ad8514f320160c13b7f46398308db88c5d5f66c166585f11`（首验件为 `1e2959bf…`，同尺寸）。release / 交付 / 已安装三份同字节，`versionName 1.18.2` / `versionCode 28`；权限仍只有开机自启、动态接收器与通知三条，无 `INTERNET`（另按 [`aapt2 dump xmltree`](output/landscape86/perms-1.18.2.log) 在 APK 字节上复核 `INTERNET` 出现 0 次），DB 仍 v10、备份仍 schema 9、设置键数不变。门禁 [gate-1.18.2b.log](output/landscape85/gate-1.18.2b.log)：`compileDebugKotlin`／`compileReleaseKotlin`／`testDebugUnitTest` 均为执行行、`w:` 0 条，42 套件 / 501 用例，失败 / 错误 / 跳过 0（早先 UP-TO-DATE 的 XML 不作读数）。
- 覆盖升级链 1.18.1 → 候选 → 首验件 → 实验件 → 首验件 → 出货件六跳，每跳前后 DB／prefs 逐字节不变；会写数据的每条腿前先做逐字节还原，末态独立核验 [final86-end.log](output/landscape86/final86-end.log) `APK_TRIPLE_MATCH 666c8ba6…` / `MATCH_DB true` / `MATCH_PREFS true` / `FINAL_OK`，含「拿从没存在过的文件走同一哈希路径」的负控。过程、九组手势归属腿、桥接复验与未运行项见 [自测报告 §33](docs/自测报告.md#33-1182-横屏落地头部压成一行与评分行钉出滚动列2026-11-20)。
- 已知代价与未测：1.0× 横屏正面词头改走 compact（0.62 系数）后字号变小（424×154 → 257×96）；2.08× 横屏背面内容带仍只有 298 px，词头加音标要拖一次才看全；≥12 字母长词、500–600 px 贴线上滑、真机与其他分辨率／密度、浅色主题、TalkBack、1.0×／2.08× 之外的字号档、横屏拼写页与旋转瞬间的草稿保留未测。

## 1.18.1 (27) — 2026-11-19

- 已识别为 gzip 的备份在解压时遇到 `ZipException` / `EOFException`，现在显示「压缩备份已损坏或不完整，请重新选择或导出备份」，保留原异常 cause；其他读取故障原样抛出，大小上限、JSON / checksum 校验、恢复行为不变，不返回半份内容。DB 仍 v10、备份仍 schema 9，设置、调度、提醒及权限未改，无 `INTERNET`。
- [build.log](output/gzip82/build.log) exit 0，76 个实际任务全部执行，42 套件 / 501 用例通过。读取器测试 6→13 例，同一组测试在旧实现上真实失败 5 例；新包实际解压 DEX 后中文整句出现 1 次，旧包及从未存在串对照为 0。
- [ciyi-1.18.1-dev.apk](dist/ciyi-1.18.1-dev.apk)：10,455,414 字节，SHA-256 `36f4215963dd6195848b9974069a10a91c5a647f69bf6ace22cf00e20dedf857`。release / 交付 / 安装三份同字节，覆盖升级 DB/prefs 字节及 16 表不变；不按与旧版相同的包大小判断身份。
- 专用 AVD 实测八种 SAF 输入：正常 JSON/gzip 预览取消；非法 JSON、缺 checksum、checksum 不符、更高 schema、gzip CRC 损坏及头截断均实见错误，后两种中文整句完整。独立核验 [verify-final.json](output/gzip82/verify-final.json) **160/160、exit 0**；18 个负控捕获预期失败，另 1 个行重排阳性对照通过。
- 新中文提示另做显示矩阵补验（不改代码）：1.0×／2.08× 字号 × 竖屏／横屏 四档 × 三输入共 12 流程，八份拒收取景逐字转录并以亮度墨迹带判完整（2.08× 竖屏折两行、2.08× 横屏单行 1,498 px 墨宽），恢复预览末行改用像素判据后四档均未被裁剪。独立核验 [verify-final.json](output/display83/verify-final.json) **303/303、exit 0**，自测 109/109（98 负控 / 10 阳性对照），124 张取景绑定 A/B 同字节 XML 与 PNG 摘要；15 张耐久表不变，仅当前刷卡未提交计时合计增长 94,630 ms，随后 DB 与显示设置逐字节还原。作废的 51 帧采样腿整条归档于 [partial51/](output/display83/partial51)。
- 运行后 15 张耐久表不变，两份草稿仅允许当前刷卡未提交计时增长；先核对真实运行后状态，再还原 DB/prefs，16 表及显示设置回到基线，仅清理本轮自有夹具。过程与未运行项见 [自测报告 §30](docs/自测报告.md#30-1181-损坏-gzip-中文提示与回归2026-11-19) 与 [§31](docs/自测报告.md#31-1181-中文提示的大字号与横屏补验2026-11-19)；未跑真机、完整恢复、大文件压力或全部旧功能 UI 回归，历史证据不冒充本轮结果。

## 1.18.0 (26) — 2026-11-19

- 抽屉「学习工具」新增「自主小测」：全词库搜索或已有卡片夹选词，1–20 个不同词条，先回忆再揭示，自评「想起了 / 还需练习」或跳过；结果回看、仅重练待巩固、重新选词保留原选择。自评不代表正确率或掌握度。
- 小测不计时，不写学习或拼写记录，不改排期、每日目标、里程碑或提醒。只保留当前进程内状态，旋转 / 进程存活时退后台可继续，确认离开或进程结束后清空；不新增数据库表、设置键、备份字段或权限，无 `INTERNET`。
- 个人释义优先，null 才回退词库，显式空白释义不能加入；选词时保留原文快照，展示沿用强边界只读分行。查询采用取消与请求代次保护；小测全屏拦截底层刷卡 / 拼写触摸，并禁用抽屉手势。
- [build-release.log](output/quiz79/build-release.log) exit 0；42 套件 / 494 用例通过（模型新增 25 例、控制器 15 例）。隔离字节码变异使 9 / 4 例失败，真实旧控制器使同条件刷新回归用例 1 例失败；不把 runner 缺类错误算作负控通过。
- [ciyi-1.18.0-dev.apk](dist/ciyi-1.18.0-dev.apk)：10,455,414 字节，SHA-256 `6080b96cc4e91538b8c82d74f53a412464b992e581713bc91db58e3e32f1b83e`；release / 交付 / 安装三份同字节。DEX 新类定义各 1、旧包及不存在类对照为 0；覆盖升级前后 16 表逐行不变。专用 AVD 的交互、数据与有限显示矩阵见 [自测报告 §27](docs/自测报告.md)，不代表 Canvas / 真机或旧功能全量回归。
- [独立核验](output/quiz79/verification.json) 91/91、exit 0；故意错误的自检 35/91、exit 1（56 项预期失败）。计时阳性对照刷卡 / 拼写分别 +7,168 / +8,016ms，小测内约 32 / 33 秒的会话记录不变；最终恢复前 15 耐久表和 prefs 未变，随后数据库 / prefs 逐字节恢复、16 表及显示设置回到基线。

## 1.17.7 (25) — 2026-11-19

- 释义增加强边界只读分行，仅用于刷词卡片背面与完整词条详情：在内嵌的独立词性标记或原文已有的顺序编号前插入换行；不新增编号、项目符号，不做语义提取，也不把一行承诺为一个独立义项。
- 分号不是分行依据，原始字符、空白、编号与既有行尾均保留；括号 / 引用中的标记、小数和版本号受到保护，无法确定的结构保守保留。个人修订仍优先，`null` 回退词库原文、显式空字符串隐藏释义；原文查看、编辑器、搜索、拼写、导入导出和备份不套用分行格式。
- 最终构建 [output/build78-final.log](output/build78-final.log) exit 0；测试 XML 汇总 40 套件 / 454 用例，失败 / 错误 / 跳过均 0，其中新增 `MeaningLayoutTest` 25 例。变异对照 [output/mutation78/](output/mutation78/)：baseline 25 例全绿、noop 19 例失败、semicolon 20 例失败；不借用 1.17.5 / 1.17.6 的门禁或设备计数。
- 最终开发包 `dist/ciyi-1.17.7-dev.apk` 为 10,422,646 字节，SHA-256 `96221e79d540b9f0484016f50ad868f936137684e177925fbfa9e845afb9a266`，已安装且安装字节与交付件相同。新 APK 含 `MeaningLayout` 描述符，1.17.6 对照包不含该描述符；权限集合不变、无 `INTERNET`。
- DB 仍 v10、备份仍 schema 9；不改设置、调度、提醒或挑战玩法。门禁、产物身份与有限设备证据见 [自测报告 §26](docs/自测报告.md)；独立核验 [output/device78-verification.log](output/device78-verification.log) 为 48/48、exit 0，自检档 41/48、exit 1（7 项预期失败）。两档字号、原文不回写、个人覆盖 / 留空 / 回退、长文尾行可达均有本轮设备证据；数据库 / 偏好已逐字节恢复、字号回到 1.0。不宣称全设备验收或所有功能无回归，以下版本保留历史证据，不代表 1.17.7 重跑。

## 1.17.6 (24) — 2026-11-19

- 「从备份恢复」的预览对话框在确认按钮之前新增一行实况读数：`本机有 2 个未完成会话（刷卡 80 张 · 1 张已暂存评分 · 拼写 60 词 · 1 个正在输入 · 未提交计时 40 分）。恢复后这些进度会放弃，从队首重新开始。` 这行数字是点下备份文件那一刻现读 SQLite 易失会话表 `study_resume` 算出来的，不是缓存也不是样例。此前「备份会清掉正在进行的会话」只写在文档 §9 的散文里，用户在按「合并 / 替换全部」之前看不见自己正在放弃什么（[AppRoot.kt:683](app/src/main/java/com/ciyi/app/ui/AppRoot.kt#L683)）。
- 聚合口径单独成为一个纯函数 [ResumeSummary.kt](app/src/main/java/com/ciyi/app/data/ResumeSummary.kt)：刷卡行按队列卡片数计，已暂存评分只算草稿档位 `!= CardFlow.NO_GRADE` 的那几张；拼写行按词数计，正在输入只算输入框非空的会话；计时取这些草稿里**尚未落库**的前台时长之和（已提交进 `review_log` 的时长不在其中，也不会因恢复而丢），满 60 秒才出现分钟分项且取整数下取整。解不开的行、队列为空的行按「没有可放弃的东西」跳过，不报错也不计入会话数；会话数为 0 时整行不出现。取行按 `ORDER BY scope`（[WordRepository.kt:632](app/src/main/java/com/ciyi/app/data/WordRepository.kt#L632)），保证同一份数据读出的顺序可复现。
- 这条读数只是告知，不构成承诺：确认恢复之后这些进度仍然会被放弃（清续读、重建队列、`undoCount = 0`、删 `resume_*` / `last_ord_*` 偏好键）——这一串是原有行为，本轮一字未改，只是把它显示出来。
- 新增 7 条 JVM 用例 [ResumeSummaryTest.kt](app/src/test/java/com/ciyi/app/data/ResumeSummaryTest.kt)（39 套件 / 429 用例，此前 38 / 422），并做了两条变异对照：把暂存评分计数改成恒 0 → `feedRowCountsCardsGradesAndDurations`、`bothKindsAggregateIndependently` 两条失败；去掉「空队列算没有」那道 `continue` → `emptyQueuesAreNotCountedAsUnfinishedSessions` 一条失败。两次都 exit 1，还原后全绿，证明用例不是摆设。日志 [output/mutation1-1176.log](output/mutation1-1176.log) / [output/mutation2-1176.log](output/mutation2-1176.log)。
- 变异循环改过 `src/main` 的源码，所以产物身份重新取证一遍：还原后的 `ResumeSummary.kt` 与变异前**逐字节相同**（脚本比对，不是眼看），随后重跑一键入口 [output/gate-1.17.6c.log](output/gate-1.17.6c.log) `BUILD SUCCESSFUL in 43s`、`76 actionable tasks: 3 executed, 2 from cache, 71 up-to-date`，产出的 `dist/ciyi-1.17.6-dev.apk` 与本轮更早那趟（[output/gate-1.17.6b.log](output/gate-1.17.6b.log)，76 个任务全部执行、`BUILD SUCCESSFUL in 2m 34s`）字节相同。也就是说：源码内容相同 ⇒ 产物相同，这条 `UP-TO-DATE` 在此处恰好是正向证据而不是可疑读数。
- 开发包 `dist/ciyi-1.17.6-dev.apk` 为 10,406,262 字节，SHA-256 `29060cd68420afabe4d29ba9f08e0aa3bc9421095b2ff4590e1f4fd9b76e5399`。字节数与前几版相同是巧合，版本身份只认哈希。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 在跑的 `base.apk` 就是这份字节，`dumpsys package` 读到 `versionName=1.17.6 versionCode=24`。DB 仍 v10、备份仍 schema 9、设置键数不变（完整备份 31 键 / 自动快照 20 键）、无新增权限、无 `INTERNET`。
- 设备核验 [output/verify-device77.cjs](output/verify-device77.cjs) → [output/device77-verification.log](output/device77-verification.log) **40/40、exit 0**，四趟取证（真数据 × 对照，1.0× 与 2.08×）。最硬的一条是 `NUM-MATCH`：核验脚本用 JS 独立重算 `study_resume` 原文得出期望串，与 uiautomator 读到的字符串逐字相等（`命中=点文件前`，`millis=2416543/2421103/2421103` 三个时刻只差计时、其余五项逐位相同）；2.08× 那趟同样逐字命中。
- 反向对照一次到位：`CONTROL-ABSENT` 在删空会话表的对照趟里判「对话框仍在（合并导入按钮读得到）、删除当场表确实为 0 行、这一行整条不在」；`COUNTER-CONTROL` 让归零用的同一个计数器在真数据帧读到 1、对照帧读到 0；`NEVER-EXISTING` 用一条从没写过的近邻串「个已完成会话」在两趟里都是 0 次，防匹配器恒真；`CONTROL-VALID` 判被删的那批行按同一口径确实能凑出读数（不是「本来就什么都没有」）；`APK-STRING` 拆交付 APK 的 dex 数串片段（新串片段各 1 次、近邻串 0 次，只认 `TOTAL` 行——字符串落在 `classes2.dex`，读第一行会拿到 0）。
- `--self-test` 把三个门限抬到全部真实读数之上（墨迹余量 1→60px、离裁剪边 ≥0→≥400px、缩放比 1.9→9）并把期望串换成不会出现的串：**8 项转红、exit 0**（[output/device77-verification-selftest.log](output/device77-verification-selftest.log)），红的是 `NUM-MATCH` ×2、`NOT-CLIPPED` ×2、`INK-MARGIN` ×2、`TEXT-SCALES`、`LINE-GROWS`，即判数字、判裁剪、判长高的三条链子真会失效。
- 排版读数：1.0× 首屏即完整可见（行盒 748x150、墨迹 745x131、四向余量 11 / 8 / 1 / 3px）；2.08× 需要下滑，实测滚 2 下才整行落进正文可见区（行盒 748x618、墨迹 743x578、余量 23 / 17 / 3 / 3px，离正文容器裁剪边 264px）。常量说明句盒高 200 → 536px（比值 2.68），读数行墨迹 131 → 578px（比值 4.41，因换行从 3 行变 6 行）——都证明这两行随字号老实长高，不是固定 dp 容器。
- 数据足迹：四趟 `learning_events` 304 / `review_log` 173 / `undo_stack` 0 / `lexicon` 7830 前后一致且四趟互不相同处为零；取证全程只点「取消」（`undo_stack` 两端为 0 正是「一次都没真恢复过」的旁证），`shared_prefs` 逐字节回到 `8867898e…`（提醒 22:00 等夹具未动），`study_resume` 回到本轮开始前快照（去掉 adb 转储带来的 `\r` 尾巴后逐字节相同），`font_scale` 测完回 1.0。
- 过程与本轮最该留的教训记在 [自测报告 §25](docs/自测报告.md)：对话框正文是**裁剪视口**，`uiautomator` 报的盒子恰好止于裁剪边，只按「≤ 屏幕下沿」判可见会把拦腰切字判成完整（第一版就是这么漏的）；被裁帧的盒高一定偏小，所以「随字号长高」要用逐帧最大盒高；未提交计时是活的，渲染瞬间与单次快照可能跨分钟边界，逐字相等必须允许命中三个时刻之一；对照趟 DELETE 之后应用回前台会自己再写回 1 行，得核对那行确实是同一份；抽屉里按 BACK 在抽屉已关时是退出应用；`pragma journal_mode=delete` 下外部读要重试；adb 输出是 CRLF。
- 残留与未运行：2.08× 下这一行默认在首屏之外、要靠下滑发现，可发现性未做用户测试；「确认恢复之后确实放弃」这条链路本轮没重跑（1.14 的合并/替换实测覆盖过，本轮只验读数正确显示与取证不越界）；浅色主题、≥3.0× 极端缩放、横屏、真机、TalkBack 播报未验收；把读数按会话拆开列（例如「刷卡 2 个会话各多少张」）未做。本轮未改：挑战玩法、分层调度、义项模型、草稿只读导出。

## 1.17.5 (23) — 2026-11-18

- 抽屉「调度算法」副标题改口：原句「FSRS-5 **更贴合记忆曲线** · 随时切换，不重置进度」的前半句是一条我没有证据的效果断言——本应用从未做过任何记忆保持率对比，两套算法各自记状态、谁也没被实测过。现改为「FSRS-5 与 SM-2 两种算法 · 随时切换，不重置进度」（[CiyiDrawer.kt:1118](app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt#L1118)），只陈述「有两套、可切换、不动进度」这三件已验为真的事。
- 文档里同一处说法的散文版一并改掉，并显式补上免责声明：「两者谁记得更牢，本应用没有实测数据，不作比较」（[使用与构建说明 §9](docs/使用与构建说明.md#9-备份与恢复)）。改完全量 grep `贴合记忆|更贴合|记得更牢|保持率更高|效果更好`，在 `build/` 与 `output/` 之外只剩这条免责句。
- SM-2 保留可切换（本轮另一条待定项按此收口）：默认仍是 SM-2，两套算法状态各自保存在 progress 的镜像列，切换只重算到期、不重置进度。移除 SM-2 能简化代码但会失去回退、老数据要迁移，收益不在本轮。
- 本轮产品侧改动只有上面一句 UI 文案与一句文档，没有触碰状态逻辑、数据路径、设置键与排期，因此不新增 JVM 用例、不做变异对照（没有可失效的行为断言，改动由设备证据把关）。门禁 [output/build-1.17.5.log](output/build-1.17.5.log)：`BUILD SUCCESSFUL in 1m 40s`、`76 actionable tasks: 15 executed, 61 up-to-date`，38 套件 / 422 用例，失败 / 错误 / 跳过均 0，最新测试 XML 时间戳晚于两处源码改动、交付副本时间戳又晚于 XML。DB 仍 v10、备份仍 schema 9、无新增权限、无 `INTERNET`。
- 那一趟里 `compileReleaseKotlin` 是 `UP-TO-DATE`（同源码在本会话更早一趟已编过），所以「产物来自当前源码」不能只靠构建日志与时间戳链说——新增判据 `APK-STRING` 直接拆开 `dist/ciyi-1.17.5-dev.apk` 数 dex 里的串：新串片段 `与 SM-2 两种算法` 出现 1 次、旧串片段 `更贴合记忆曲线` 0 次，并带一条从没存在过的对照串 `与 SM-9 两种算法` 也是 0 次，证明这个计数器不是恒返回 1。工具 [output/tmp1717/apkstrings76.ps1](output/tmp1717/apkstrings76.ps1)。
- 开发包 `dist/ciyi-1.17.5-dev.apk` 为 10,406,262 字节，SHA-256 `ee63fa48566bd9daeb3760748d160892e7e2763037c2780bede0a73a473eb90a`。字节数与 1.17.4 相同是巧合，版本身份只认哈希。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 安装的即该字节，`dumpsys package` 读到 `versionName=1.17.5 versionCode=23`。
- 文案变长带来的排版风险按大字号缺陷同一口径量了：新串 1.0× 行宽 594 → 617px（+23px，盒高与下缘余量 66px / 19px 未动，仍未越出抽屉可视宽）；2.08× 折成两行 66 → 276px（比值 4.18，说明这一行随字号老实长高、不是固定容器），墨迹 698x195、下缘余量 37px，标题 + 副标题 + 两个 chip 四节点齐全且都在盒内（余量 12~46px）。核验 [output/verify-device76.cjs](output/verify-device76.cjs) → [device76-verification.log](output/device76-verification.log) **38/38、exit 0**。
- 四条反向对照：`CONTROL-KNOWN-OLD` 用升级前装的 1.17.4 帧，串判据在那儿判出「旧串在、新串缺席」；`COUNTER-CONTROL` 让归零用的同一计数器在旧帧读到 1，免得那个「0」是写死的；`APK-STRING` 的对照串（从没存在过）与旧串片段同为 0；`--self-test` 把期望串反过来、把余量门限 1→60px 与单行比值 1.9→9 抬到实测之上、把 APK 内新串期望改成 0，16 项转红、exit 0（[device76-selftest.log](output/device76-selftest.log)）。
- 去掉「更贴合记忆曲线」之后选中态是否还看得出来，用像素判而非肉眼：两档下都恰好一个 chip 的字色是 sage 强调色（`147,177,154`，G−B=23），另一个是中性软墨（`195,190,178`，G−B=12），且带强调色的那个正是「SM-2」——与三份 prefs 快照及现装的 `algo_mode=SM2` 对上。取证全程没点过 chip，所以这条同时是「本轮没动调度状态」的证据。
- 数据足迹：`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与本轮起点相同；`shared_prefs` 停在提醒基线 `8867898e…`（冷启复读会带 `recordRecent` 这类读路径副作用，收尾逐字节还原后再复验），`font_scale` 测完回 1.0。
- 取证与核验脚本自身踩到的三个坑留档在 [自测报告 §24](docs/自测报告.md#24-调度算法文案改口一句没有证据的断言2026-11-18)：取景不足把视口切边读成了裁剪（副标题盒高误读 49 / 140、两个 chip 干脆不在树里）、「冷启」少了一步 force-stop 因其实测的是恢复态、杀进程后头一两秒 `uiautomator` 回 `null root node` 会让核验直接崩。
- 残留与未运行：浅色主题下的选中判据未测（字色阈值是按暗色的 sage / 中性差标的）；点击 FSRS chip 后的选中态转移未测，本轮对 chip 只读不点；「哪套算法记得更牢」依旧没有实测数据；SM-2 的长期去留（用户是否还在用）未决。本轮未改：挑战玩法、分层调度、义项模型、跨设备未提交会话备份契约。

## 1.17.4 (22) — 2026-11-18

- 修复统计页「自定义 → 布局」里上下移按钮在大字号下被削掉箭头尖：`StatisticsLayoutEditor.kt:185` 的 `StatisticsMoveButton` 原本是 `IconButton`（内容硬定 48.dp）里放 `Text("↑"/"↓", titleLarge)`，2.08× 下箭头文本盒被夹成 63x132、墨迹 29x69 且下缘贴着盒底（余量 0px），而同一支在 1.0× 是 14x36、按字号应放大约 75px。现改为自摆一个可生长的盒——`Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape).semantics { …; role = Role.Button }.clickable(…))`，48dp 只做触摸下限。修复后 2.08× 文本盒 63x171、按钮盒 132x171、墨迹 29x75 且下缘余量 33px；1.0× 逐项未动（30x83 / 132x132 / 14x36，前后 1.0× 裁切图 SHA-256 相同）。
- 第一版修法是无效的，也记在这里：只把调用方的 `size(48.dp)` 换成 `sizeIn(min…)` 之后，`IconButton` 仍在自己内部串了一次 `size(48.dp)`，外层下限拦不住内层硬定高——装机重测 2.08× 读数与缺陷帧逐数相同、截图像素哈希也相同，被核验脚本三条断言当场抓出。该版字节 `84c123f9…` 只在本机 `dist/` 与测试 AVD 上存在过、未对外交付，已被最终字节覆盖。过程与教训见 [自测报告 §22.3](docs/自测报告.md#223-第一版修法是死的本轮最该留的一条)。
- 这一处当初为什么漏：1.17.3 的机械扫描只把 `Box(` / `Column(` / `Row(` 当容器，`IconButton(` 与项目自定义可组合整层进不了候选，账本 §21.3 第 9 行因此写成「无文字可裁」。新增 [output/scan74.cjs](output/scan74.cjs) 把任何 PascalCase 可组合调用都算开括号候选，当前字节读数 `固定 dp 尺寸 193 行 → 任何可组合调用紧邻 66 → 块内有文字 29`；29 处里新增真缺陷只有这一处，其余按源码定性（`Checkbox` 固定盒里只有矢量勾、命中的 `Spacer` 是文字的兄弟节点而非父容器等）。
- 本轮只改一个按钮的容器写法与版本号，不改文案、状态逻辑、数据路径，因此不新增 JVM 用例、不做变异对照（位移由设备证据把关）。一键入口 `./build-apk.sh -q` exit 0，测试 XML 汇总 38 套件 / 422 用例、失败 / 错误 / 跳过均 0，最新 XML 时间戳晚于源码改动、交付副本时间戳又晚于 XML。DB 仍 v10、备份仍 schema 9、设置键数不变、无新增权限、无 `INTERNET`。
- 开发包 `dist/ciyi-1.17.4-dev.apk` 为 10,406,262 字节，SHA-256 `186329d4471b5353c87c4627b2b01e47f7d40f938d35200864920fc42c4498c0`（绑定这一次构建）。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 安装的字节与交付副本相同。核验 [output/verify-device74.cjs](output/verify-device74.cjs) → [device74-verification.json](output/device74-verification.json) 为 29/29 通过、exit 0；`--self-test` 那趟把四个阈值改成不可能满足的值，5 项转红、exit 1。前后截图与放大裁切在 [docs/shots/v1174/](docs/shots/v1174)。
- 数据足迹：`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与本轮起点相同；取证全程没点过保存，`shared_prefs` 停在 `8867898e…`（提醒 22:00 等夹具未动），`font_scale` 测完回 1.0。
- **§22.6 的欠账已补齐**：扫描里剩下的 28 处「固定 dp 容器 + 字号未知」候选全部上设备量完，核验 [output/verify-device75.cjs](output/verify-device75.cjs) → [device75-verification.log](output/device75-verification.log) 45/45、exit 0（`--self-test` 4 项裁剪判据转红、exit 0）。结论：除 §22 那一处外没有新缺陷。顶栏 IconTap 46/48dp 的 5 处盒子在 2.08× 下盒高比 ≤1.07（按字号应 ≈≈2.08），同行文字全部长到 ≥1.9×、墨迹下缘余量 5~39px；今日 tab 的 6 行 Checkbox 行盒 132→182px 兑现了 `heightIn(min=48.dp)` 的 min 语义；布局编辑器 6 模块标题 + 副标题 + 页脚在 2.08× 下余量 14~21px；朗读钮 30dp 站点因本机 AVD 未装 TTS 引擎显式记「未覆盖」。过程、读数与三条被裁定为非缺陷的几何信号（`长按排序 marginBox=-38`、禁用态 `↑ INK none`、视口切边 11 处 + 缺位 12 处）见 [自测报告 §23](docs/自测报告.md#23-73-大字号候选站点的设备实测字号未知与固定-dp-容器账本2026-11-18)。
- 残留与未运行：按钮命中区只做了几何推断，新增的 39px 高度能否点着未实测；TalkBack 播报、真机、3.0× 以上极端缩放、横屏未验收。本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。

## 1.17.3 (21) — 2026-11-18

- 修复刷词页底部提示在大字号下被压成一条切片：`FeedScreen.kt:476` 的提示盒原本写死 `Box(Modifier.height(18.dp))`，而 11.5.sp 的文字随系统字号长高、盒子不随——2.08× 下墨迹只剩 9px 高的一条横带，笔画上下都被削平（圈选第③处的同类站点，非同一控件）。现改为 `heightIn(min = 18.dp)`，并给这段文字显式 `lineHeight = 13.sp` + `PlatformTextStyle(includeFontPadding = false)` 让行高贴住墨迹。2.08× 文本盒 408x50 → 408x94、墨迹高 9px → 62px（宽 400px），墨迹下缘"整行全亮"的切片特征从 119px 降到 24px；1.0× 是对照腿：墨迹 190x30 与修复前逐像素相同，中心只上移 7px。
- 修复学习记录改判面板第二个动作 chip 只剩一个字：`ExtrasScreens.kt:1716` 的「纠正当时的误标 / 现在重新复习」原本是两个 chip 挤在一个 `Row` 里，`RecordChip` 带 `clip(RoundedCornerShape(100.dp))` 且文字 `maxLines = 1`，2.08× 下第二个 chip 被压到 106px，屏幕上只看得见「现」。现改为 `FlowRow`（横竖都 `spacedBy(8.dp)`），第二个 chip 文本盒 106px → 408px、墨迹宽 398px；1.0× 仍与修复前一样两个 chip 同行（top 都是 1201）且宽度 231 / 198 不变。下面那排档位 chip 是同一处写法，一并换成 `FlowRow`（`ExtrasScreens.kt:1733`）；实测 2.08× 三个档位文本盒 136x121 与 1.17.2 逐像素相同，说明它本来没裁，改它是为了不再依赖"同行还剩多少宽度"。
- 同类站点的机械扫描与账本：[output/scan73.cjs](output/scan73.cjs) 全量扫 `ui` 包 16 个文件里"精确 `height(N.dp)` / `size(N.dp)` 且块内出现 `Text(`"的容器，逐层计数由脚本自己打印（194 行精确尺寸 → 开括号紧跟 Box/Column/Row 21 行 → 块内确有 `Text(` 11 处候选），11 处逐处读源码定性——8 处是 `Spacer` 的兄弟节点而非父容器、1 处是 `Canvas` 进度环、1 处是矢量图标、1 处是隐藏输入框占位，**没有新增缺陷站点**。横向另补一刀：非 `Spacer` 的精确 `.width(N.dp)` 只有 6 处，其中 3 处是发丝线 / 进度条轨道 / 抽屉面板宽，真正夹住文字的三处（`DetailLine` 74.dp、`LogLine` 90.dp、`CheckDay` 56.dp）都是折行而非裁切，其中补签日历在 2.08× 把「11/04」折成两行、墨迹完整，已用像素裁切固定为证据。逐项结论与证据见 [自测报告 §21](docs/自测报告.md#21-1173-大字号同类缺陷体检固定尺寸容器账本2026-11-18)。
- 本轮只改三处容器写法与一段文字的行距，未改任何文案、数据路径、排期或设置项，因此不新增 JVM 用例、不做变异对照（没有可失效的行为断言，位移由设备证据把关）。全量门禁 [output/gate-1.17.3.log](output/gate-1.17.3.log)：`BUILD SUCCESSFUL in 3m 52s`，76 个任务 30 个实际执行 / 46 个 up-to-date，38 套件 / 422 用例失败 / 错误 / 跳过均 0。DB 仍 v10、备份仍 schema 9、设置键数不变、无新增权限、无 `INTERNET`。
- 开发包 `dist/ciyi-1.17.3-dev.apk` 为 10,406,262 字节，SHA-256 `3152b31e1e9da3bcf3bbc9b1c70668a4485b83b60ef3cef5a15052739de001e8`（绑定这一次构建）。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 安装的字节与交付副本相同。核验 [output/verify-device71.cjs](output/verify-device71.cjs) → [device71-verification.json](output/device71-verification.json) 为 29/29 通过（`--self-test` 那趟把阈值改成不可能满足的值，翻转 13 项、exit 1，证明断言真的会失败；另外 16 项是取证帧存在性与结构关系，不参与翻转），前后截图与放大裁切在 [docs/shots/v1173/](docs/shots/v1173)。
- 数据足迹：`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与本轮起点相同（全程未提交任何改判，面板都是滑开后用返回键收起）。`shared_prefs` 本轮唯一变动是 `recent_words` 多了一个浏览过的词条 ID（`recordRecent` 的最近看过列表，读路径副作用），已用 `output/postheader116-prefs.xml` 逐字节还原，终态 SHA-256 回到 `8867898e…`（提醒 22:00 等夹具未动），`font_scale` 测完回 1.0。
- 取证脚本自身的坑已修并留档：`leg71.cjs` 原先用 `ui.cjs dump` 的 stdout 做节点判定，而那份 stdout 只有 `text|cx,cy|bounds`、既没有 `<node` 也没有 `content-desc`，导致 `tapExact` 一直报 NOMATCH、按形态找日历格的两个滚动函数也永远找不到——现统一改成读 dump 落盘的原始 XML。
- 残留与未运行：2.08× 下改判面板动作 chip 折行后，第二个 chip 与档位排在按钮行以下，需要滑一下才看得到（未选操作时「保存」本就禁用，不构成误提交）；真机验证、TalkBack 播报、3.0× 以上极端缩放、横屏、抽屉以外的矢量图标"相对显小"观感仍未验收。本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。

## 1.17.2 (20) — 2026-11-17

- 修复统计页「今日」指标格在 1.3× 以上非预设档字号下塌成一列：列数判定原本写死 `fontScale <= 1.3f`，而系统字号预设最大就是 1.3，于是用户手调的 1.31× / 1.5× 都落进「单列」分支，914px 宽的格子里只放 177px 的标签。现改为按实测宽度决定：用 `rememberTextMeasurer()` 量最宽的标题 / 单位行，放得下半格内容宽就两列，放不下才单列（中文任意位置可折行，半行会切成词中折行）。实测 1.0× / 1.31× / 1.5× 都是两列且第二列左缘同为 590px，2.08× 按规则退回单列——这是设计意图，不是回归。
- 修复刷词卡片「复习」徽标被撑成方块：`ReviewPill` 的 10.sp 文字带系统字体留白和默认行距，文本盒高约 2.4em，加上不随字号缩放的固定内边距后 2.08× 得到 166x154 的近正方形。现给该文字显式 `lineHeight = 12.sp` 且 `PlatformTextStyle(includeFontPadding = false)`，字体族仍为 `FontFamily.SansSerif`。边框盒 1.0× 103x82 → 103x55、2.08× 166x154 → 166x98，墨迹宽 53 / 113px 不变且四边都在盒内（±2px 为亚像素取整）；默认字号下这个标签也随之变矮，属于同一处修复的正常结果。
- 中间修法被否并留档为反例：把标签 / 单位规格抽成顶层 `TextStyle` 常量再走 `style =` 传参会丢掉基础样式的行高，1.0× 下标题盒从 66px 缩到 40px、单位盒缩到 37px（宽度不变），等于在默认字号引入位移。已回退为 `Text(..., fontSize =, letterSpacing =)` 的参数形式，只共享 sp 常量；测量侧仍用裸 `TextStyle`，因为判定只看前进宽度、与行高无关。新增两条断言把这个坑钉住：`AFTER-NO-DRIFT-100`（1.0× 六个标题 / 单位盒与修复前 1.17.1 逐像素相同）与 `REVERT-PROBE-DRIFT-FOUND`（被否掉的中间修法确实缩水，证明前者会失败）。
- 圈选四处的结论：① 统计页今日指标 = 缺陷，已修；② 抽屉 200% 的字形图标列 = 已由 1.17.1 修好，本轮在同一台 AVD、同一份 1.17.2 字节上复核未回归（「拼」字形墨迹 1.0× 为 28x29、2.0× 为 55x56，同比 1.93 倍并越过旧固定盒的 55px 上限）；③ 刷词卡片徽标 = 缺陷，已修；④ 设置 → 显示里的字号列表只是被圈的设置界面，不是缺陷。
- 本轮只改布局判定与一处文字行距，未改任何文案、数据路径、排期或设置项，因此不新增 JVM 用例、不做变异对照（没有可失效的行为断言，位移由设备证据把关）。全量门禁 [output/gate-1.17.2.log](output/gate-1.17.2.log)：`BUILD SUCCESSFUL`，76 个任务 13 个实际执行 / 63 个 up-to-date，四个编译与测试任务本轮都实际跑过，38 套件 / 422 用例失败 / 错误 / 跳过均 0，无 Kotlin 警告。DB 仍 v10、备份仍 schema 9、设置键数不变、无新增权限、无 `INTERNET`。
- 开发包 `dist/ciyi-1.17.2-dev.apk` 为 10,406,262 字节，SHA-256 `e9e48617d9e9eda5bd8a69a576295b6b388d24888cc9f368cf4ea25e6bf5b8f7`（绑定这一次构建）。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 安装的字节与交付副本相同。核验 [output/verify-device70.cjs](output/verify-device70.cjs) → [device70-verification.json](output/device70-verification.json) 为 32/32 通过（`--self-test` 那趟翻转 20 项期望、exit 1，证明断言会失败），前后截图与放大裁切在 [docs/shots/v1172/](docs/shots/v1172)。
- 数据足迹：`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与本轮起点相同（本轮只截图与翻页，未刷卡），`shared_prefs` SHA-256 仍为 `8867898e…`（提醒夹具未动），`font_scale` 测完回 1.0。
- 未运行：真机验证、TalkBack 播报、3.0× 以上极端缩放、抽屉以外的其它固定尺寸容器（如助记标签——本轮圈选里没有它，未动）、横屏下的列数判定、把「按实测宽度选列数」升级为全局设计规范。本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。过程与边界见 [自测报告 §20](docs/自测报告.md#20-1172-非标字号下统计页与卡片徽标排版复核2026-11-17)。

## 1.17.1 (19) — 2026-11-17

- 修复抽屉里所有「用文字当图标」的行在大字号下被裁成残片：`ActionRow` 的图标位原本是 `Box(Modifier.size(20.dp))`，而字形（`↶` `×` `↑` `⇄` `↺` `表` `包` `录` `拼`）按 sp 定字号、随系统字号长高，方框不随——本 AVD 密度 2.75 下 20.dp 恰为 55px，1.5× 起所有文字图标都被夹死。现改为 `Box(Modifier.width(20.dp * fontScale.coerceAtLeast(1f)))`，只锁宽度、把高度交回文字，并给图标列留出同比宽度。矢量图标行本就不受影响（trailing 用 `size(N.dp)`）。
- 量化口径：修复前 1.5× / 2.0× 的 `↶` 节点都是 55x55（同行标题已 102 / 121px 高），修复后 63x95 / 77x116；`×` 33x55 → 33x99，`↑` 37x55 → 37x119。图标列与标题列间距实测 43–68px 全为正，未重叠。1.0× 是对照腿：`↶` 墨迹宽仍 44px、图标左缘仍 x=73、标题左缘仍 155px，默认字号排版零位移；大字号下标题左缘从 155 移到 183（1.5×）/ 210（2.0×），即 `(fontScale-1)×20dp` 的让位。
- 顺带关闭 §18.6 的未运行项：1.0× / 1.5× / 2.0× 三档都跑了逃生口两行，失败副标题与放弃副标题逐字完整、以多行折行呈现（1.5× 各 h=200，2.0× 各 h=396），未出现省略号，底部仍在视口内。
- 本轮只改容器尺寸，未改任何文案、字号、状态逻辑与数据路径，因此不新增 JVM 用例、不做变异对照（没有可失效的行为断言）。全量门禁 [output/gate-1.17.1.log](output/gate-1.17.1.log)：`BUILD SUCCESSFUL in 3m 26s`，76 个任务全部执行，38 套件 / 422 用例，失败 / 错误 / 跳过均 0，无 Kotlin 警告。DB 仍 v10、备份仍 schema 9、设置键数不变、无新增权限、无 `INTERNET`。
- 开发包 `dist/ciyi-1.17.1-dev.apk` 为 10,406,262 字节，SHA-256 `5b31950e4b4de17fade705444663380c7eac115857c8638c52196b1f018d3dac`（按 §17 口径绑定这一次构建）。设备侧 `pm path` + `sha256sum` 证实 `emulator-5554` 上安装的字节与交付副本相同。核验 [output/verify-device69.cjs](output/verify-device69.cjs) → [device69-verification.json](output/device69-verification.json) 为 27/27 通过（`--self-test` 那趟翻转 4 项期望得 23/27、exit 1，证明断言会失败），前后截图在 [docs/shots/v1171/](docs/shots/v1171)。
- 数据足迹：事件 302→304（新增 2 条均为测试刷卡且都 `revoked=1`），`review_log` 173→173，`undo_stack` 终态 0，词库 6 / 词条 7830 不变，`shared_prefs` SHA-256 与本轮起点相同（提醒夹具未动），`font_scale` 测完回 1.0。
- 记录未修两项：① 手工把 `undo_stack.before_json` 改坏时，`UndoStack.kt:66` 在守卫之前就 `decode`，抽屉副标题会直出异常原文（`'{}'` → 「Value {} of type org.json.JSONObject cannot be converted to JSONArray」，`'[]'` → 「Failed requirement.」）而不是 §18 的口径文案；逃生口仍可用，只有直接改库才可达。② 2.0× 下从抽屉顶部到逃生口要约 21 次滑动，修复前后同样 21 次，入口很深这件事本轮没动。
- 未运行：真机验证、TalkBack 下这些图标的播报、非标字号档（1.31× / 2.08×）与 3.0× 以上极端缩放、抽屉以外的固定尺寸容器（统计页今日指标格、卡片「记」徽标只做了源码定位）、矢量图标行在大字号下"相对显小"的观感验收、多设备并发写同一库。本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。过程与边界见 [自测报告 §19](docs/自测报告.md#19-1171-抽屉字形图标的大字号裁剪修复2026-11-17)。

## 1.17.0 (18) — 2026-11-17

- 撤销守卫拒绝后不再需要靠整库重置或恢复备份清栈：抽屉里的「撤销上一次标记」失败时，副标题直接显示失败原因，其下追加一行「放弃这条撤销 / 只移除这条撤不掉的凭据，学习记录与排期不变」。该入口是上下文的，只在真的失败过之后出现，正常态与栈空时都不多占一行。
- 放弃动作只弹栈顶一条凭据，`learning_events`、`review_log`、进度快照、`revoked` 计数一行不动；放弃后栈里其余凭据仍可正常撤销。反馈文案「已放弃「X」的撤销凭据，学习记录未改动」。
- DB 仍 v10、备份仍 schema 9，设置键数不变（完整备份 31 键 / 自动快照 20 键），无新增权限、无 `INTERNET`，不改排期算法、不新增提醒。撤销栈本就不进备份，因此放弃动作不影响任何备份内容。
- 新增用例 `UndoStackTest.discardingTheTopRemovesOnlyTheCredential`。全量门禁 [output/gate-1.17-header.log](output/gate-1.17-header.log)：76 个任务全部执行，38 套件 / 422 用例，失败 / 错误 / 跳过均 0，无 Kotlin 警告。变异对照 [output/gate-1.17-mutation.log](output/gate-1.17-mutation.log)：把 `UndoStack.pop()` 改成「返回但不删行」后 4 条用例失败、`BUILD FAILED`，恢复源码后重跑通过。
- 开发包 `dist/ciyi-1.17.0-dev.apk` 为 10,406,262 字节，SHA-256 `e24559a55261f1d7335a54754a619e7a3d57341ece4634221499507abce9cdba`（按 §17 口径，该哈希只绑定这一次构建）。设备证据在专用 AVD `ciyi_test` / `emulator-5554`：1.16→1.17 覆盖安装后读数 124 已学 / 297 事件 / 173 复习记录 / 撤销栈 0 / schema v10 不变；以直接写入 `undo_stack` 一条查不到事件的 `event_key` 做故障注入，复现守卫拒绝，再验证失败态、放弃态与放弃后仍可撤销。截图 [01 失败态抽屉](docs/shots/v117/01-undo-error-drawer.png)、[03 撤销成功反馈](docs/shots/v117/03-undo-success-caption.png)、[04 放弃反馈](docs/shots/v117/04-discard-caption.png)、[05 栈空整行消失](docs/shots/v117/05-stack-empty-no-undo-row.png)。
- 升级前后数据库 dump 差异只落在 `learning_events` / `study_resume` / `sqlite_sequence`：事件 297→302（5 条均为本轮测试刷卡且都已 `revoked`），`review_log` 173→173，`undo_stack` 0→0，词库 6 / 词条 7830 不变，`shared_prefs` 前后 SHA-256 相同。核验 [output/device68-verification.json](output/device68-verification.json) 为 27/27 通过（含 3 项负对照，并用 `pm path` + `sha256sum` 比对设备上实际安装的 `base.apk` 字节；`--self-test` 那趟把两处交付哈希期望写错，得 25/27、exit 1，证明断言会失败），完整过程与未运行项见 [自测报告 §18](docs/自测报告.md#18-117-撤销凭据逃生口2026-11-17)。
- 未运行：真机验证、TalkBack 读屏下新增行的播报顺序、字体缩放 200% 下失败副标题折行排版、多设备并发写同一库、把守卫拒绝做成自动重试（本轮只给出口，不自动清栈）。本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。

## 1.16.0 (17) — 2026-11-17

- 学习统计新增可选第六模块「学习里程碑」（`MILESTONES`），默认隐藏；旧五模块偏好升级后也保持隐藏，不替用户打开。通过「学习统计 → 自定义 → 布局」启用、调整顺序并保存；取消放弃草稿，恢复默认仍只显示原五模块。
- 100 / 500 / 1000 词阈值按全部历史中识词（`REVIEW`）与专项刷卡练习（`PRACTICE`）的不同单词去重，跨日期、跨词库，不受当前库、核心词筛选、现有或已删除词库归属限制；这是「学习过」而非客观掌握。拼写、系统事件、未来记录及撤销事件不计入；未被任何事件关联的旧 `review_log` 纳入，已关联撤销事件的日志不能作为旧记录回退计数。
- 达成状态即时由保留历史推导，不新增持久化成就或解锁记录。撤销某词唯一有效学习记录会回退；单词重置保留历史，整库重置删除相关学习历史后累计数可能回退。不新增通知或权限、不改排期、不连带改变既有提醒。本轮不新增挑战玩法、义项模型、会话备份或分层调度。
- DB 仍 v10、备份仍 schema 9；布局仍走 `settings.statistics.order` / `hidden`，完整备份 31 个设置键、自动快照 20 个，不另备份累计词数或达成状态。旧五模块配置规范化时在顺序末尾和隐藏集合中加入 `MILESTONES`。
- 修复实际 1.5 倍系统字号下共享 `ScreenHeader` 副标题裁切：`app/src/main/java/com/ciyi/app/ui/ExtrasScreens.kt:1796` 从固定 `height(56.dp)` 改为 `heightIn(min = 56.dp)`。最终包复验统计副标题，并对使用同一顶栏的搜索页做 1.5 倍字号回归，不推广为全页面无障碍验收。
- 最终全量门禁 [output/gate-1.16-header.log](output/gate-1.16-header.log)：38 套件 / 421 用例，失败 / 错误 / 跳过均 0，76 个任务全部执行，1m51s。[output/gate116-verification.json](output/gate116-verification.json) 确认测试结果晚于源码、无源码晚于 APK，并以四个负控检查计数与新鲜度守卫。无 Kotlin 警告，Gradle 10 弃用与原生库符号剥离提示仍在。
- 开发包 `dist/ciyi-1.16.0-dev.apk` 为 10,406,262 字节，SHA-256 `4785c1e23409317147ee69c6f738959c524a53d4d4e0e4e703998e0ac5eb0055`；构建原件 `app/build/outputs/apk/release/app-release.apk`、交付副本与专用 `emulator-5554` / AVD `ciyi_test` 安装包三者一致，证据 [output/delivery116-verification.json](output/delivery116-verification.json) 为 `pass: true`。权限集合不变，无 `INTERNET`。
- 分包设备证据：首轮 `6c55ddfe…` 完成旧设置升级、默认隐藏、取消、全隐藏及初次横屏；最终 `4785c1e2…` 完成重新启用 / 置顶排序、既有 124 词样本读数（100 已达到 / 500 还差 376 / 1000 还差 876）、真实备份合并与配置恢复、稳定横屏、大字号副标题修复、搜索顶栏及卡片夹列表/夹内/详情/难词空态/学习记录五页补测（自测报告 §16.9，15 张非会话表与全部偏好保持不变）。进程重启 PID `20779 → 22845`，COLD `TotalTime: 5145 ms`，仅为单次观测，不是性能基准。不将首轮或 1.15 的历史路径记成最终包重跑。
- 真实完整导出 `output/backup116.json` 为 2,918,816 字节，内容校验和 `7d3f3e1edee94c4d0308bca92dfed420c5cd64d589e7188f9f8c7d1de4357299`，11 张备份表逐行一致、31 个设置键集合匹配（不代表全部偏好逐值核对）；UI 合并带回里程碑启用并置顶的配置。恢复前 `output/auto116.json.gz` 为 717,114 字节 / 20 个设置键，保留合并前默认隐藏配置。既有通用 `output/verify-backup115.cjs` 本轮以这两份 116 文件为输入独立校验通过（含内容校验和与变异负控），结果见 [backup116-verification.json](output/backup116-verification.json)、[auto116-verification.json](output/auto116-verification.json)，不是沿用 1.15 备份结果。
- 终态经 UI 恢复默认：15 张非会话表与 `pre116` 基线精确一致，`study_resume` 按备份契约排除，不声称会话或全库字节恢复。偏好仅 `statistics` 因 `order` / `hidden` 加入 `MILESTONES` 而不同，其余偏好不变；既有提醒总开关 / 渠道开关 true、22:00、声音 / 震动 / 横幅 true 均保留。显示恢复为 `user_rotation=0`、自动旋转 `1`、字号 `1.0`。
- 最终截图：[里程碑](docs/shots/v116/final-milestones.png)、[大字号](docs/shots/v116/final-large-font.png)、[稳定横屏](docs/shots/v116/final-landscape-verified.png)、[搜索顶栏大字号](docs/shots/v116/header-search-large.png)、[合并恢复](docs/shots/v116/restored-milestones.png)。`docs/shots/v116/final-landscape.png` 捕获的是旋转中的临时竖屏，不能作为横屏证据。设备仅验证 124 词样本，未伪造学习数据；精确 0 / 99 / 100 / 499 / 500 / 999 / 1000、时间边界与唯一事件撤销等属于 JVM 覆盖。真机、Canvas、TalkBack、故障注入、完整跨设备恢复、旧备份 × 设备阈值矩阵未运行；完整分包证据与限制见 [自测报告 §16](docs/自测报告.md)。
- 构建脚本修复：`build-apk.sh` / `build-apk.bat` 原把交付副本硬编码成 `dist/ciyi-1.15.0-dev.apk`，1.16 构建会静默覆盖 1.15 历史包，现改为从 `versionName` 派生并在读不到版本号时退出；Gradle 固定 `--no-daemon`（本机 AGP 9.4.0 在守护进程下会假报插件缺失）并透传额外参数；副本复制移到构建成功之后；删除会误装共享设备的 `adb install -r` 提示；`build-apk.bat` 原 LF + UTF-8 中文在 CP936 控制台下解析错位而完全无法运行，已改 CRLF 并加 `chcp 65001`。两脚本实跑通过，核验见 [output/script67-verification.json](output/script67-verification.json) 与 [自测报告 §17](docs/自测报告.md#17-一键构建入口修复与产物不可复现2026-11-17)。
- 重要口径：debug 签名 release 包**不可复现**——同源码 `--offline --rerun-tasks` 全量重建得到 `42be9af9aa85376b01f399a708006d89ddd472b35ec609a1c7e942407d025046`（字节数同为 10,406,262），与已验收 `4785c1e2…` 不同。本文与 README、自测报告引用的 APK 哈希一律绑定具体一次构建；重建前请先备份已验收字节包，重建后还原并重跑交付核验。
- 本轮未改：挑战玩法、分层调度 / SM-2 保留、义项模型、跨设备未提交会话备份契约。

## 1.15.0 (16) — 2026-11-17

- 新增个人修订与笔记：详情页普通按钮、长按拿起后的「修订/笔记」区双入口；释义、例句、例句翻译、助记与笔记独立于原文保存。同词跨词库共享，逐项恢复原文或全部恢复（保留笔记），明确留空不会回退原文。每字段最多 20,000 字符，超长拒绝而非截断。
- 保存后更新现有卡片与详情，不换当前卡片、不提交学习评分、不改变排期；编辑期间暂停计时，离开未保存草稿需确认。抽屉「个人笔记」默认开启，仅控制卡片背面显示；详情始终展示非空笔记。
- 拼写模式打开当前词详情或编辑器只记录「已看答案」，不提前产生尝试；之后显式检查才记录作答，看过答案的首次检查不算独立答对。修复长按斜拖被翻面抢占，以及背面滚动在拿起状态抢走手势的问题。
- DB v9→v10 新增个人内容表；备份 schema 8→9，完整备份 31 项设置、自动快照 20 项。冲突逐词选择整份本机或备份内容，保存前再次验证双方未变化，不按时间戳静默择新。旧备份合并保留个人内容，替换清空；替换需二次确认，操作前快照失败即中止。CSV 与词库包仍只导出原始词库内容。
- 修复卡片首行被顶栏遮挡：按顶栏实测高度留出内容区；横屏评分区改为紧凑 FlowRow，避免第三档挤成两行。最终包横屏首行 y=414，三档标签同在 y=792–858；实际 137 字符内容可滚至完整笔记，未做 20,000 字符设备边界测试。
- 最终全量门禁 `output/gate-1.15-layout-final.log`：38 套件 / 410 用例，失败、错误、跳过均 0，76 个任务全部执行，1m46s。开发包 `dist/ciyi-1.15.0-dev.apk` 为 10,406,262 字节，SHA-256 `f3c831d8fdc60dc3167b142ffeada6710a7e3ac941610e717b6cd5296c789d3b`；构建原件、交付副本与专用模拟器安装包三者一致，无 `INTERNET` 权限。日志仍有 Gradle 10 弃用与原生库符号剥离提示，不记为无警告构建。
- 历史验证包 `565aff…` 实际完成完整导出、两词混合冲突合并、schema 9 替换、schema 8 合并与替换、gzip 自动快照恢复。替换按语义和引用映射验证全部 11 张备份表：新备份 / gzip 为 27,615 行，旧备份为 27,613 行；167 条事件与评分日志关联及全部非 ID 字段保真，保留原始时长与审计字段。不将内部 ID 重分配、清除续读与撤销栈误报成全库字节一致。
- `565aff…` 还验证了篡改拒绝（15 张非会话表与偏好不变）、左右手拿起/取消/翻面及拼写预览；独立备份与设置比较均有会失败的变异对照。编辑留空、恢复原文、脏草稿取消、旋转与停表细节属于早期 `d98e…`。最终 `f3c831d8…` 仅重跑横屏顶栏/评分布局、137 字符滚动至完整笔记、竖屏正反面翻面、拿起→编辑器/取消及 UI 原文清理；终态保留两条四覆盖 NULL、笔记为空的重置标记，不宣称全库或全部偏好精确回到测试前。分包证据与终态见 [自测报告 §15.9](docs/自测报告.md#159-最终布局回归与终态核验)。真机、Canvas、TalkBack、故障注入、完整长内容/大字体矩阵及 CSV/词库包隐私的设备导出仍未运行。

## 1.14.0 (15) — 2026-11-17

- 统计改为今日、连续天数、学习日历、词库覆盖、记忆质量五模块；自定义中可显隐、长按排序（边缘自动滚动）或用上下移按钮调整，支持恢复默认布局。模块选项仅保存后生效，取消放弃草稿。
- 日历支持 8 / 12 / 26 周、周一起始或周日起始、不同单词数（`WORDS`）/ 学习次数（`ATTEMPTS`，含拼写）/ 有效时长（`TIME`）；与每日目标及打卡共享 00:00 / 04:00 分界。日期明细可精确跳转该业务日的刷卡记录，返回回到统计。
- 覆盖可看当前或全部词库，各词库以一条堆叠条显示未学 / 学习中 / 已掌握，用 21 / 30 / 60 天间隔作为掌握代理。质量默认折叠，可看近 7 / 30 / 90 天；评分是自评而非客观正确率，拼写正确率独立呈现且可隐藏。
- 修复旧统计日期和评分查询遗漏 `GROUP BY`；新聚合保留早期未关联事件的评分日志，排除撤销事件，时长每条最多计 `120000 ms` 后按日求和，历史 `NULL` 与实测 0 区分显示。
- 完整备份已确认 schema 8 / 30 个设置键，`settings.statistics` 与导出的自定义选项逐项一致；UI 合并恢复成功带回非默认统计选项，`progress` 124 行、`learning_events` 297 行全字段与基线一致，`review_log` 173、补签 0，其他表计数不变，唯 `study_resume` 由 2→1（按设计清除旧会话后创建当前会话）。恢复前自动快照实读 19 个设置键，统计配置精确对应恢复前的默认值；完整导出与自动快照均通过独立校验和与篡改负控，证据见 `output/backup114-verification.json`。旧备份缺统计项时保留本机选项；数据库仍 v9、备份仍 schema 8，不新增权限、不修改排期、不连带开启提醒。
- 最终门禁 [output/gate-1.14-delivery.log](output/gate-1.14-delivery.log) 以 `--offline --no-daemon` 全量重跑：36 套件 / 376 用例，失败 / 错误 / 跳过均 0，76 个任务全部执行，耗时 1m57s。`app/build/outputs/apk/release/app-release.apk` 与独立复制的 `dist/ciyi-1.14.0-dev.apk` 分别核验为 10,357,110 字节、相同 SHA-256 `a188ab49ca4960c42386b7d04334e4ed969bae11180fde4dcb7893396a5a73bf`，无 `INTERNET` 权限；最终包已安装至 `emulator-5554` / AVD `ciyi_test`。
- 设备证据分包：早期 SHA-256 `8bcb7c1b15a42a9d88714772ac8b438757c31598d1c40ea175cdc36375da134b` 完成日历 8 / 12 / 26 周、4 点分界、精确日期历史、横屏及 1.5 倍字号拖动；之后仅改覆盖堆叠条与连续天数提示，最终包重跑全量门禁，并完成覆盖、质量、默认布局、显隐切换、补签与备份测试，不宣称早期所有设备测试均在最终包重跑。证据见 [自测报告 §14](docs/自测报告.md)。未运行：真机、Canvas、TalkBack、多指针、夏令时 / 自然跨日、强制 I/O 失败、新统计设置的替换恢复及缺统计项旧备份的设备恢复；JVM 已验证统计配置编解码及旧备份缺项保留本机值，不代替替换恢复的整条设备链路。

## 1.13.0 (14)（历史）— 2026-11-17

- 每日目标支持「词数 / 时长 / 两者都要」，默认仍为词数。时长预设关闭 / 5 / 10 / 20 分钟，自定义 0..600；补偿仅影响词数，时长模式的补偿打卡开关置灰但保留原值。
- 前台刷卡以单调时钟累计毫秒，提交评分才进入目标统计；抽屉、详情、后台、载入、长按操作面板与卡片内弹窗暂停。未提交累计值随本机续读保存，更正保留原耗时、撤销排除原耗时；统计按每条最多 2 分钟限幅后求和，原始值不截断。
- 数据库 v9 为事件增加可空 `duration_ms`，旧事件不回填；没有时长记录的历史日只豁免时长维度，组合目标仍检查词数。备份 schema 8 支持恢复 2..8，模式/分钟数随备份走，本机 `time_goal_since_day` 不导出。
- 走查修正：纯时长模式的词数补偿文案、载入和卡片内弹窗误计时、切库/进程重建丢失已保存的未提交累计值，以及跨业务日回到应用时目标读数未刷新。
- 全量 33 套件 / 324 用例通过，release 构建成功、无 `INTERNET` 权限。开发包 SHA-256 `28030f4c7360f80632854e7cd7f4eba9ec1e46ed2e42c9c82de95e5cd34bfd69`。设备证据、前后两次构建的区别与未运行项见 `docs/自测报告.md` §13；不以 JVM 通过替代设备验收。

## 1.12.0 (13) 开发中 — 2026-11-16

本节描述已接入的源码，并已完成本机模拟器设备验收（通道为 adb + AVD `ciyi_test`，非 Canvas live surface）。证据与未测项见 `docs/自测报告.md` 第 12 节，用户可见的行为口径在 `docs/使用与构建说明.md` §4.15。下方旧版本的实测描述为历史记录，不应用于当前版本。

- 抽屉新增「提醒」节，把「应用会不会在没有打开界面时打扰你」集中到一处：**两级开关**——「主动提醒」总开关（等同「关闭全部主动提醒」）与「每日复习提醒」渠道开关，任意一级关闭都既不排闹钟也不发通知；**四档时刻**预设 08:00 / 12:30 / 20:00 / 22:00；**三种表现**「声音 / 震动 / 顶部横幅」独立勾选，副标题明说「通知栏始终有这一条 · 下面三项决定它有多显眼」。总开关关闭时渠道开关置灰但保留勾选，时刻与表现两行整体隐藏。
- **所有主动提醒默认关闭**，新装、升级、恢复备份之后都不会突然开始提醒。提高补偿强度、开启严格模式、改每日目标或补签额度一律不连带改动这两个开关——判定收在纯函数 `core/ReminderPolicy.kt`，有 JVM 用例遍历时刻/声音/震动/横幅的全组合来证明「除两级开关外没有任何字段能打开通知」。
- 通知权限只在用户打开渠道开关时申请（`ui/AppRoot.kt`）；拒绝则提示「未授予通知权限，提醒无法显示」并保持关闭。总开关本身不弹权限。设备终态读数 `POST_NOTIFICATIONS: granted=true, flags=[USER_SET|…]`，`USER_SET` 证明是用户答过弹窗而非默认授予。
- 表现方式落到**通知渠道重建**：Android 8 之后渠道建好即不可改，于是把规格编进渠道 id `ciyi_reminder.<优先级>.<声音>.<震动>`，换档时新建渠道并删除本应用命名空间下的旧渠道，**包括 1.11 及更早那条不带后缀的 `ciyi_reminder`**。设备实读收尾时只剩 `ciyi_reminder.4.1.1` 存活，四条历史项全部 `mDeleted=true`。
- 闹钟用 `setInexactRepeating(RTC_WAKEUP, …, INTERVAL_DAY)`，触发时刻由 `nextTriggerAt(now, hour, minute, zoneOffset)` 算：当天未到点取当天，已过点顺延次日同一时刻。设备实读三条：20:00 → `origWhen=2026-11-16 20:00:00.000`、22:00 → `…22:00:00.000`、08:00（当时已过）→ `2026-11-17 08:00:00.000`，`repeatInterval=86400000`。省电策略下的投递延迟不承诺，界面文案照实写「系统省电策略可能让通知略有延迟」。
- `Reminder.show()` 在触发时刻**重新读一次状态**，所以「按旧状态排下的闹钟」到点也不会替用户保留打扰：总开关关闭时直接广播 `ReminderReceiver` 也产出 0 条通知记录（独立于闹钟侧的负控）。
- **备份只带参数、不带开关**：`reminderHour` / `reminderMinute` / `reminderSound` / `reminderVibrate` / `reminderPop` 五项进 JSON 备份与自动快照，两级开关有意不进——恢复旧备份或换新设备之后仍要用户自己打开提醒。设备侧用两份真实导出（`…-1352` 与 `…-1354`，参数分别 22:00+全开 与 08:00+仅声音）跑完整合并导入：prefs 三项跟着变、两级开关原样保留、live 渠道从 `4.1.1` 换成 `3.1.0`、闹钟改到 `2026-11-17 08:00`，而 `learning_events` 293 / `max(id)` 8552 / 当天 distinct 129 / `progress` 124 / `review_log` 173 全部不变。备份 `settings` 从 22 键增至 27 键；DB 仍 v8、备份仍 schema 7。
- 修复（升级静默停掉已开的提醒）：总开关是本轮新增的 prefs 键，1.11 及更早的设备没有这个键，而「首次遇到总开关缺失时继承渠道开关」的迁移当时只写在 `MainViewModel.loadSettings` 里；闹钟与渠道由 `Reminder.ensure` 直接读 `Reminder.stateOf`，不经过 VM，于是读到 `masterEnabled=false`。设备上的现象是装完 1.12.0 后 ciyi 闹钟 0 条、没有带后缀的新渠道，而界面两个开关看起来仍是开的。现在迁移规则收进 `ReminderPolicy.migrateMaster` 并由 `stateOf` 承载，`loadSettings` 的提醒七项一律改读 `stateOf`——同一规则只存在一处。用例 `upgradeInheritsMasterOnlyUntilItIsWritten` 钉住四组合，破坏性对照（改回「总是以 prefs 为准」）得到 `20 tests completed, 1 failed`。
- 顺带收掉 API 面：`Reminder.refresh` 无调用方（删除），`schedule` / `cancel` / `ensureChannel` 收窄为 private，避免外部绕过 `ReminderPolicy` 直接排钟。
- 最新 32 个 JVM/SQLite 套件、272 个用例通过（0 失败/错误/跳过），release 构建成功；APK 为 1.12.0 / versionCode 13、10,275,190 字节、SHA-256 `724c152697adfbdf6fc3685ac2b4160e6601a6623127275b176414cc206a213a`、无 `INTERNET` 权限（权限读数仍只有 `POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED` 与本地动态广播权限）。新增套件 `ReminderPolicyTest` 20 例。
- 设备侧已验：四档时刻与顺延次日、两级开关的四种组合（关闭时闹钟 0 条）、总开关关闭后的置灰与隐藏态、渠道重建与旧渠道清理、横幅实投递（`id=7302`、`importance=4`、渠道 `ciyi_reminder.4.1.1`）、开机复活正负对照（`am force-stop` 清闹钟后用显式组件广播 `BootReceiver`）、权限只在渠道开关时申请、五项参数的备份往返、以及「改补偿强度 2→4 + 每日目标 10→20 之后总开关仍 false、闹钟仍 0 条」。为取证在抽屉里发过两次未先确认屏上内容的手势，事后用 sqlite 复核未产生任何写入（最新事件时间戳早于手势），此后抽屉手势一律由 `output/drawer-scroll.sh` 的遮罩门禁把关。仍未验：真实到点自动弹通知、声音与震动的听感振感（模拟器无音频与马达）、替换恢复分支对提醒五项的处理、勿扰模式组合。

## 1.11.0 (12) — 2026-11-16

本节描述已接入的源码，并已完成本机模拟器设备验收（通道为 adb + AVD `ciyi_test`，非 Canvas live surface）。证据与未测项见 `docs/自测报告.md` 第 11 节。下方旧版本的实测描述为历史记录，不应用于当前版本。

- 抽屉「每日目标」节新增第四行「漏学补偿」：一条 0..4 档滑条 + 一行**具体任务量**读数。读数不写"惩罚等级"这类抽象说法，而是直接说今天多学几个、欠账来自多久——例如「今天多学 5 个 · 近 30 天欠 8 个（来自 1 天）」；强度 0 显示「不追加任务 · 仍欠 8 个」（欠账仍如实呈现，只是不加压）；没有欠账时显示「最近没有欠下的进度，今天学满 10 个就算完成」。默认停在中间档 2。
- 追加量随每日目标缩放，且**永远不超过真实欠账**：设备实测每日目标 10 词时右端只到 8（该值按刻度本应是 10，被裁剪到实际待补）；把目标改成 100 词后同一档右端标签为「每天多学 100 个」，而实际读数 98 个——同样被 `min(刻度值, 待补)` 裁剪。不靠无上限加压、也不靠抹掉已学成果来惩罚漏学。
- 欠账口径（`core/Backlog.kt`，纯函数，无 Android 依赖）：只看近 30 个业务日内「那天学过、但没达到当时目标」的差额；一天学满或没学都不算欠账；`goal_policy_since_day` 之前的历史天一律承认，不追溯欠账；目标关闭的天不产生欠账。
- 新增开关「补偿计入打卡」（默认关）。关掉时保底完成即打卡，补偿单独显示为一行；开启后今天的目标抬到「每日目标 + 追加量」才算打卡，且**只抬今天**，历史天的数字与连续天数不受影响。三处读数一致：开关副标题「开启后今天要有 150 个才算打卡」、统计页目标环与「还差 29」、刷词页顶栏「今日 121 / 150」。
- 补签与补偿互不干扰：补签仍按 10.1 的额度与格子逻辑走，本轮未改其行为。
- 持久化两键闭环：`backlog_intensity`、`strict_makeup` 进 prefs、备份导出 settings、备份导入与破坏性操作前的自动快照；缺键的旧备份按当前值处理，不回填默认。`DB schema` 仍为 v8、备份 `SCHEMA_VERSION` 仍为 7（新键可选）。设备实测：导入 1.11 导出的备份后滑条与开关回到导出时的档位；导入缺这两键的 schema-6 旧备份后本机三键原样保留。
- 修复一：合并恢复对"备份已是本机历史前缀"的场景仍在每次多补一批 BASELINE 锚点。1.10 的守卫只认「尾部本身是锚点」这一种形状，本机在备份之后又学过时条件继续成立——同一备份自合并一次即多写 45 行。现改为比较尾部事件的 `after` 与当前进度（`LearningJournal.tailReaches`），事件流自己已追平就不再追加。
- 修复二（数据完整性，更严重）：BASELINE 锚点会把排期**回写成更旧的状态**。`append()` 原先对非 PRACTICE 的事件一律写回进度，而 `restore()` 的前置锚点用的是备份侧事件的 `before`，于是每合并一次外来历史，本机对应词的 `ease / interval / reps / last_review` 就退回备份里的旧值。设备夹具实测有 14 个词、85 个字段被回退（如某词从 `ease 2.55 / interval 1 / reps 1 / 今天 19:57` 退成 `ease 2.5 / interval 3 / reps 2 / 11-12`）；连续两次合并会让尾部锚点把旧值钉成终态。现锚点只记账、不写进度。
- 两个修复各补一个 JVM 用例，并都做了破坏性对照（还原旧代码后新用例确实失败）：`mergingOlderBackupAfterNewerLocalStudyAddsNoAnchors`、`mergingForeignHistoryNeverWritesOlderSchedule`。设备侧的复验走的是幂等分支（同一份真实备份自合并，事件 293 → 293、`progress` 全字段 md5 `be9b2306…` 不变），"含本机没有的事件"那条分支需要第二台机器的真实备份，判为 not-run 并记入自测报告 11.7。
- 最新 31 个 JVM/SQLite 套件、252 个用例通过（0 失败/错误/跳过），release 构建成功；APK 为 1.11.0 / versionCode 12、10,258,806 字节、SHA-256 `46bc60df8717339da1a2b7c7c0ab7f38fe2f46dff0010021ae9d3ee1759f8516`、无 `INTERNET` 权限（权限读数仍只有 `POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED` 与本地动态广播权限）。
- 设备侧已验：五档强度读数与 `Backlog.addFor` 预测逐字一致（含 8 个的裁剪档）、目标 100 词下的「50 / 98 个」跨量级裁剪、严格模式三处一致、无欠账文案、force-stop 冷启动后档位与开关持久化（含 `goal_policy_since_day` 未被写回）、两键的备份导出/导入正负对照。为造欠账而直接改过 prefs 的四个键（目标、强度、严格、政策日）全部复原；两轮抽屉滚动脚本在抽屉已关闭时误发上滑，产生 22 条真实"熟词"标记，全部用应用自己的撤销逐条退回（当天词数回到 121，撤销残留 0）。仍未验：待补缺陷分支的设备级复现、多周真实欠账规模下的整页读数、严格模式与补签同时开启时点格子的优先级、提醒设置（下一切片）。

## 1.10.0 (11) — 2026-11-16

本节描述已接入的源码，并已完成本机模拟器设备验收（通道为 adb + AVD `ciyi_test`，非 Canvas live surface）。证据与未测项见 `docs/自测报告.md` 第 10 节。下方旧版本的实测描述为历史记录，不应用于当前版本。

- 抽屉新增「每日目标」节，排在「学习」之后、提醒设置之前，共三行刻度：今日达标词数（关闭 / 5 / 10 / 20 / 自定义，默认 10；自定义弹框只收 0..500 的整数，非预设值时该 chip 显示「自定义 N」）、一天从几点算起（零点 / 凌晨 4 点，默认零点）、每月补签次数（关闭 / 1 / 2 / 4，默认 2）。三行都用 FlowRow 排布，超宽自动换行。
- 打卡口径按裁定落地：从今天起算，历史天照旧承认。首个启用日写进 `goal_policy_since_day`，早于它的日子只要学过就算达标，不回写任何历史数字；统计页页脚注明该日期与口径变更日期。
- 目标与连续天数按跨词库去重的不同单词计：`learning_events` 里 `kind IN ('REVIEW','PRACTICE') AND revoked = 0` 的 `COUNT(DISTINCT lexicon_id)`，同一天在四级学 6 个、六级学 5 个算 11 个。拼写尝试（`spell_log`）不算学过，SWITCH / RESET / SOFTEN / BASELINE 也不算。统计页其余模块仍按当前词库口径，页脚把两种口径分开写清。
- 统计页新增两张卡：目标环（环内是今日去重词数，达标转强调色，目标关闭时显示「关」；下方副文案分达标 / 还差 N 个 / 已关闭三种，额度大于 0 时再补一行「本月补签还能用 X / Y 次」）与连续天数卡（当前连续大号数字 + 最长连续 + 今天是否打卡 + 14 格打卡条：实心 = 达标、描边 = 补签、浅色 = 学过没达标；点未达标空格花额度补签，点描边格取消并退回额度）。
- 达标只在刷词页顶栏加一行轻提示（「今日目标已完成 · N 个」/「今日 N / M」），不弹窗、不打断刷词，也不因为达标就停止送新词。
- 配比逻辑收进新的纯函数模块 `core/DailyGoal.kt`（24 个 JVM 用例：业务日分桶、达标判定、grandfather 口径、补签额度与「今天还在进行中不可补」、当前/最长连续、窗口内格子标记）；读数落在新的 `data/DailyGoalStore.kt`（10 个 JVM 用例，sqlite-jdbc 直测跨词库去重、撤销与系统事件不计、凌晨分界把早学习归前一天、`dayStart` 与分桶口径一致、补签写入必须在事务内、v8 迁移不动事件表）。
- SQLite v8 / 备份 schema 7：新表 `streak_makeups(day, created_at)`，只改展示口径、不伪造学习记录；备份导出与导入含该表，v6 及更早的备份缺该键按空处理。补签的添加与取消都走事务。
- 持久化四键闭环：`daily_goal_words`、`day_boundary_hour`、`makeup_quota` 进备份 settings 并随恢复回写；`goal_policy_since_day` 有意不进备份——换机后本机首日重新计算，历史日一律按「学过就算」承认。
- 删除旧口径：`StatsDetail` 不再带 `streak` / `bestStreak`（原先按当前词库分别扫日期），连续天数的单一事实来源改到 `DailyGoal`，顺带省掉一次全表 DISTINCT 扫描。
- 修复：合并恢复重复补写 BASELINE 锚点。同一备份每「合并导入」一次，事件表就多一批 `BASELINE`（本机实测 183 → 228 → 273，永不收敛）；根因是收尾锚点只比较「备份最后一条事件的 after」与当前进度，补完之后两者仍不等，下次再补。现在若尾部已经是同一条进度的 BASELINE 就不再追加。设备实测修复后第二次合并保持 228 条、`review_log` 与 `progress` 计数不变；`LearningJournalTest` 补了第二次恢复的断言，并在还原旧逻辑的对照下确认该断言会失败。
- 最新 30 个 JVM/SQLite 套件、231 个用例通过（0 失败/错误/跳过），release 构建成功；APK 为 1.10.0 / versionCode 11、10,258,806 字节、SHA-256 `fd06bd5b8d79ac0d1bef7456ec51864edf57d956ab40f61725374b7e8b5cf1fa`、无 `INTERNET` 权限。已 `install -r` 到本机模拟器实测：v7 → v8 升级后 11 张表行数逐项一致（banks 6 / lexicon 7830 / bank_words 19165 / progress 124 / review_log 173 / learning_events 183 / spell_log 13 / study_resume 3 / undo_stack 20 / card_folders 2 / folder_items 3），抽屉底部版本号显示 1.10.0。
- 设备侧已验：顶栏与统计页的今日词数与独立 SQL 读数逐字一致（零点口径 121、切到凌晨 4 点后 121、插入一条 01:00 的测试事件后零点口径变 122、4 点口径仍 121，测完即删并复算回 183 条）；补签与取消补签的额度读数（2/2 → 1/2 → 2/2）与格子样式（描边 ↔ 浅色）双向正确；三行刻度与自定义对话框（输入 15 → `daily_goal_words=15` → chip 显示「自定义 15」）持久化生效；备份导出含 `streak_makeups` 与三个设置键、合并导入后补签行回到库里。仍未验：目标关闭档与额度为 0 时的整页样式、替换恢复对补签表的清空语义、真机（他人正在用无线调试，未占用设备）、以及磁盘满等既有未测项。

## 1.9.0 (10) — 2026-11-16

本节描述已接入的源码，并已完成本机模拟器设备验收（通道为 adb + AVD `ciyi_test`，非 Canvas live surface）。证据与未测项见 `docs/自测报告.md` 第 9 节。下方旧版本的实测描述为历史记录，不应用于当前版本。

- 抽屉新增「新词与复习配比」：一条带刻度的滑块，六档从左到右为「只学新词 / 新词为主 3∶1 / 均衡 1∶1 / 复习为主 1∶2（推荐）/ 复习为主 1∶3 / 只复习」，当前档名实时显示在滑块上方，推荐档带「（推荐）」后缀。默认停在 1∶2 —— 这是待验证的产品默认，不是科学结论。
- 滑块只决定队列里两者的多少，不改算法算出的到期时间：切换刻度前后 `progress` 各状态的 `due_at` 之和逐字相同，验收读数见自测报告。
- 替换掉原先写死的「每 4 张新词插 1 张复习」（`REVIEW_EVERY = 4`）。配比逻辑收进新的纯函数模块 `core/StudyMix.kt`（无 Android 依赖，14 个 JVM 用例覆盖——1.10 这轮复核时把当时误写的 13 例更正过来，总数不变，含全刻度 × 容量 0..40 × 两侧可用量的不变量穷举）。
- 分配规则：按最大余数法把一次装载的容量拆成两侧配额，余数给份额大的一侧；某一侧词数不够时把空出的容量让给「离目标差得更多」的一侧，让实际构成尽量贴住所选刻度；但单侧刻度（只学新词／只复习）不交叉填补——那等于替用户改主意。复习卡在队列里均匀散布，不是先新后复两段。
- 一次装载的容量：常规 80 张（`NEW_CHUNK`），「只复习」模式 60 张（`REVIEW_ONLY_CHUNK`，沿用旧行为）。两个开关覆盖滑块：主页切到复习模式等于「只复习」，关掉「自动穿插复习」等于「只学新词」，此时滑块不影响装载。
- 每日新词/复习上限仍是硬约束，排在配比之前：上限已用满的一侧直接不去取词。设备实测在「每日新词上限 10 个、当天已超」下，均衡档的新鲜队列拿到 0 新词 + 80 复习。
- 持久化四处闭环：`ciyi_prefs` 的 `study_mix`（存枚举名）、备份导出 settings、备份导入（未知/缺失值经 `StudyMix.fromName` 回退推荐档）、破坏性操作前的自动快照。备份 `SCHEMA_VERSION` 仍为 6、DB 仍为 v7——新键可选，旧备份照常导入。
- 最新 28 个 JVM/SQLite 套件、194 个用例通过（0 失败/错误/跳过），release 构建成功；APK 为 1.9.0 / versionCode 10、10,226,034 字节、SHA-256 `7788c40b3ee512922ea51b9b88adcf80c1a1857976ecd4a3575e1a959abb61d1`、无 `INTERNET` 权限。已 `install -r` 到本机模拟器实测：`pragma user_version` 与 progress/learning_events/review_log/undo_stack/spell_log/banks 各计数、`due_at` 最小最大值在升级前后逐字一致。
- 设备侧已验：六档刻度新鲜装载的实际组成与 `StudyMix.plan/order` 预测逐位吻合（80/0、60/20、40/40、26/54、20/60、0/80）、复习散布图案、配比切换不影响到期、每日上限优先于配比、滑块读数与持久化（force-stop 重启后队列与首卡不变）。仍未验：备份导出/导入含 `newReviewMix` 的设备级往返、极端刻度下的「载入更早」追加装载、拼写模式在新队列代码下的回归、以及磁盘满等既有未测项。

## 1.8.0 (9) — 2026-11-15

本节描述已接入的源码，并已完成三轮本机模拟器设备验收（通道为 adb + AVD `ciyi_test`，非 Canvas live surface；第三轮专测「学习记录」并修出列表底部不留安全区一处）。证据与未测项见 `docs/自测报告.md` 第 8 节。下方旧版本的实测描述为历史记录，不应用于当前版本。

- 主页「刷卡 · 拼写」分段；两种模式分别续读，记住上次选择。
- 拼写界面改为大释义、音标发音、字母格与键盘完成键；可配置长度/首字母提示、约 0.8 秒自动推进、答错重拼。每十词小结支持继续、只练本组错词、错词存默认卡片夹；末组不足十词也有小结。
- 默认从当前库已学词中优先取未练/薄弱词；卡片夹专项支持当前库或跨库（含孤词）。独立 `spell_log` 记录每次尝试，不修改长期排期或日常复习次数。
- 合入多卡片夹、长按拿起、左右手自动扇区、悬停展开和松手确认；专项刷卡也不改长期排期。
- 稳定学习事件键、原记录改判及后续重放；撤销不再用旧快照覆盖后续记录，算法切换/重置/降难纳入事件链。旧版缺少可验证快照的撤销会拒绝，而非猜测恢复。
- 「学习记录」页（抽屉「学习工具」区，位于卡片夹与难词处理之后）：按词库、时间窗（今天 / 近 7 天 / 近 30 天 / 全部）、单词或释义关键词、以及「只看改过的」筛选学习事件，跨词库浏览时按日期分组。点一条记录弹出「纠正当时的误标 / 现在重新复习」两种操作并可直达词条详情，页面用明确的「保存／取消」而不靠滑动卡片改记录。改判保留原时间与身份、复用同一条评分记录、不新增学习次数、留下「改过 N 次」痕迹，并按当时时刻重算受影响状态与后续排期；「现在重新复习」才新增一次评分记录并按当下重算排期。记录已撤销时改判不可提交（保存按钮直接不可用），但可重新复习；两种写入都能被抽屉「撤销上一次标记」撤回。
- SQLite 续读与提交同事务；失败回到已保存状态，不自动循环重试写入。重置、删除、替换恢复前冻结并重载队列。
- DB schema 7 / 备份 schema 6：保留学习事件与拼写日志；撤销栈改存 `undo_stack` 表（不进备份，属易失状态）；自动快照包含校验和并支持 gzip 读取。删除词库保留单词与学习记录，历史词库引用改为 -1；恢复支持这些记录。合并遇算法差异或同一事件冲突时拒绝。
- 一键脚本先运行单测，再构建 `ciyi-1.8.0-dev.apk`；release 仍为 debug 签名，不是上架包。
- 备份与自动快照改为流式读取：自动识别 gzip，压缩源超过 64 MB 或解压后超过 128 MB 在解析前拒绝，截断包不会返回半成品内容。
- 最新 27 个 JVM/SQLite 套件、180 个用例通过（0 失败/错误/跳过），release 构建成功；APK 为 1.8.0 / versionCode 9、无 `INTERNET` 权限、Android Debug 签名已核对，并已 `install -r` 到本机模拟器实测。设备侧已验：拼写四项选项与持久化、杀进程续读、只练本组错词、长按拿起四区落位、多卡片夹归属面板、夹内专项拼写、横屏与系统字号 1.3、算法双向切换、备份导出、合并/替换/gzip 三种恢复与恢复前自动快照，以及撤销栈入表后的 v6→v7 升级、旧 prefs 凭据一次性导入、提交与凭据同事务（零间隔采样三个计数同拍 +1）、改判时凭据去重移到栈顶、撤销改判后的重放、重置词库清栈、杀进程重启后「还有 N 步可撤销」仍在；学习记录页的入口与筛选（关键词、词库对话框含全部词库、时间窗、只看改过的）、记录对话框两种操作的 DB 语义（改判：事件与评分行数不变、原时间不变、审计 +1、复用同一评分行、按当时重算；重练：新增事件与评分、按当下重算、可撤销）、已撤销记录改判被控件层拒绝（保存实读 `enabled=false`，DB 四个计数不变）、重练仍可提交（`learning_events` 20→21）、词条详情跳转与返回后筛选保留，以及列表底部导航栏留白的修复前后 bounds。仍未验：悬停展开子扇区（adb 注入不出「到位后停留」的拖动流）、磁盘满与内容提供者慢流、跨 DB 版本升级全链（本轮只测 v6→v7）、启动耗时、恢复备份后清栈的设备侧表现；旧无响应问题仍未确定根因；「载入更早的记录」按钮因设备夹具记录数不足一页（`RECORD_PAGE=100`）未在设备触发。

### 本轮设备验收发现的修复

- 合并恢复不再给全库补写基线事件：一次恢复曾写入 7848 条 `BASELINE`（`learning_events` 39→7887，库文件涨到 3.4 MB），现只为 `progress` 中确实还没有事件的词补锚点，顺带省掉七千多次逐词查询。
- 合并恢复不再重复插入评分记录：此前连续恢复每次多插 2 条 `review_log`（同值三行并存），现复用同词同库同时间同档且未被事件引用的记录 id。
- 重复合并改为幂等：备份内容已全部在本机时，不再每次多写 18 条基线锚点；新增 JVM/SQLite 回归用例覆盖该性质。
- 抽屉版本号不再硬编码 1.5.0，改读 `BuildConfig.VERSION_NAME`；设备实读「版本 1.8.0 · 所有数据仅存本机」。
- 恢复完成横幅补上「N 条复习记录」——该计数早已算出却从未展示。
- 学习记录、搜索、难词处理三页的列表底部不给系统导航栏留白：设备实读页脚「共 8 条 · 已显示到当前筛选的最早一条」位于 `[0,2169][1080,2235]`，底部 27px 压进导航栏区 `[0,2208][1080,2340]`；记录更多时页脚根本不在控件树里。补 `navigationBarsPadding()`（同文件的卡片夹两页早已这样写，这三处是漏项），修复后页脚实读 `[0,2037][1080,2103]`，搜索页末行改由列表视口在 2208 处裁剪。

### 撤销栈迁入 SQLite 事务（本轮闭合的已知边界）

- 撤销凭据原先只存在 SharedPreferences 的 `undo_stack` 键里：评分行由 SQLite 事务提交、凭据由 prefs 另写一次，两者之间没有原子保证，崩溃或写失败可造成「已评分但撤不回」或反之。
- 现在凭据存 `undo_stack` 表（DB v7，`MigrationV7`）：与评分、续读在 `saveStudy` 的同一个事务落库；撤销改为「凭据出栈 + 改判重放」同一事务，任一步失败一起回滚。更正已提交卡片时按事件键先删旧凭据再插栈顶，栈容量 20 步。
- 重置词库、删除词库、恢复备份在各自事务内清空栈；1.7 及以前遗留在 prefs 的凭据在升级后首次启动逐行导入（坏行跳过、超过 20 条截断），随后删除该键不再写入。
- `undo_stack` 有意不进备份：恢复备份后撤销栈为空，即「恢复之前的标记无法再撤销」。设备侧已实测 v6→v7 升级、旧 prefs 导入、同事务采样、改判去重、撤销重放、重置清栈与杀进程后抽屉读数。

## 1.6.0 (7) — 2026-11-15

### 卡片手势重做

- 规则：**翻面只查看，选择只暂存，上滑才提交；默认熟词，主动选择优先。**
- 正面上滑＝按「熟词」提交并进入下一张；轻点正面弹出「模糊 / 生词」，点选后暂存并翻到背面；左右滑只翻面；背面可改选三档，选中档高亮。
- 底部三枚评分按钮移除，改为一行实时说明：「上滑记为熟词」「上滑记为生词」「已记为模糊」「上滑更正为熟词」。
- 评分在翻页落定（`PagerState.settledPage`）时写库，写库串行化（Mutex），不再丢弃并发标记。
- 下滑回看不撤销；回看后改选并再次上滑会**更正**原记录：撤回旧记录后重记，撤销栈同步替换，学习次数不增加。更正为熟词会移除尚未刷到的重现卡；更正为生词/模糊会补插重现卡。

### 退出续读

- 翻页、翻面、改选时都把「单词 / 是否复习卡 / 正反面 / 暂存档位」写入 `resume_<bank>`；重建队列时把这张卡放回队首并恢复状态，不提交、不换词。
- 1.5 的 `last_word_<bank>` 升级后首次启动用作一次性续读位置，用后清除。

### 正面词性

- 新增设置「卡片字段 → 词性」（`show_pos`，默认开）：正面单词上方显示词性；关闭后词性只出现在背面释义里。备份设置增加 `showPos`。

### 兼容性

- 数据库仍为 v4，无迁移；权限集合不变，**无 INTERNET**。
- 备份 schema 仍为 4；`showPos` 为可选字段，旧备份恢复时沿用当前设置。

### 测试

- 单元测试 95 → 101：新增 `CardFlowTest`（默认档位、只向前提交、更正 vs 不重复记分、续读编解码）。
- 模拟器实测（Android 15，1.5.0 覆盖安装）：已学/待复习数据保留；轻点选档→翻面→上滑提交；下滑回看→改选→上滑更正后词条详情只有 1 条记录；杀进程重启回到同一张卡且暂存档位未丢；词性开关两种状态均正确。

## 1.5.0 (6) — 2026-11-14

### FSRS-5 可选调度

- 抽屉「学习 → 调度算法」：SM-2（默认）/ FSRS-5 随时切换，不重置进度。
- FSRS-5 默认参数（open-spaced-repetition 公开实现），三档映射：生词=Again、模糊=Hard、熟词=Good；期望保留率 0.9，间隔上限 365 天。
- 数据库 v3 → v4：progress 增加 FSRS 状态列与 SM-2 镜像列；活动列（state/interval_days/due_at）始终保存当前算法的值。
- 切换时按目标算法状态重算到期；目标算法无历史时从另一算法播种（稳定度≈间隔、难度↔ease 线性映射），两个方向都不丢进度。
- 首次切到 FSRS 时把当前 SM-2 状态写入镜像列；FSRS 评分后再回滚，仍恢复原 SM-2 历史（模拟器夹具链验证）。
- 撤销栈与 JSON 备份包含新状态列；旧撤销栈与 schema 2~3 备份兼容。

### Anki .apkg 导入

- 「导入自定义词本」新增 .apkg：离线解析 zip 内 collection.anki2，兼容旧（col.models）与新（notetypes/fields）两种 Anki schema。
- 第 1 字段=单词、第 2 字段=释义；其余字段按名称匹配音标/例句/例句翻译/助记；自动剥离 HTML、`[sound:]` 与 cloze 标记；不导入媒体。
- 预览确认后创建自定义词库；坏包/空包明确报错，不写半成品数据。

### 词库包本地交换

- 新增「导出词库包」：当前词库导出为 ZIP（manifest.json + 9 列 TSV），可传其他设备。
- 新增「导入词库包」：差量合并——新词加入对应词库；同词只补空字段，不覆盖已有内容、不重排顺序、不重置进度。

### 主题色

- 抽屉「外观 → 主题色」：鼠尾草（默认）/ 雾蓝 / 陶土 / 灰李四套低饱和强调色，浅/深双套；桌面小组件标题色随动。
- 只存本机（`accent_mode`），不写入备份。

### 兼容性

- 数据库 v4 增量迁移只加列，1.4 数据直接沿用；权限集合不变：`POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`，**无 INTERNET**。
- 备份 schema 升到 4，仍接受 2~3；1.5 备份在 1.4 上会提示版本范围拒绝恢复。
- 导入格式、包名 `com.ciyi.app`、release debug 签名均不变。

### 测试

- 单元测试 61 → 95：新增 FSRS 调度（14）、apkg 解析（10）、v4 迁移（3）、词库包交换（7）。
- 模拟器实测：1.4 → 1.5 覆盖升级不丢数据；FSRS 切换/回滚、apkg 导入、差量包合并、四套主题色均按预期工作。

## 1.4.0 (5) — 2026-11-14

### 到期预览

- 统计页新增「未来 7 天到期」柱状图：今天（含已逾期）至未来第 6 天，每天到期的词数与合计。
- 纯逻辑 `core/DueForecast.kt`：按本地日历日分桶，逾期归入今天，超出 7 天窗口丢弃；6 个单元测试覆盖边界。
- 口径跟随当前词库与「只学核心词」开关，页脚注明。

### 拼写练习

- 抽屉「学习工具」新增「拼写练习」：每轮从当前词库随机抽 10 个有释义的词（核心词开关生效）。
- 看释义与音标拼单词，可点喇叭听离线发音；判定忽略大小写、首尾空格与连续空白（`core/SpellCheck.kt`，4 个单元测试）。
- 「不会，看答案」按错误计并显示答案；每轮结束显示答对数与正确率，可「再练一轮」。
- 练习结果不写入学习进度、不影响复习排期，页脚明确说明。

### 搜索历史与最近查看

- 搜索页空查询时显示「搜索历史」：最近 8 条去重查询，点按恢复查询，可一键清空；打开搜索结果或按键盘搜索键时记录。
- 「最近查看」：最近 8 个打开过的词条（跨页面全局记录），显示学习状态与所属词库，点按直达详情。
- 历史与最近查看存于本机 SharedPreferences，不写入备份、不联网。

### 小组件放置前配置

- 添加桌面卡片时弹出配置页：为这一张卡片单独选择词库与「只显示核心词」，默认取应用内当前设置。
- 配置保存在 `widget_bank_<id>` / `widget_core_<id>`；配置过的卡片不随应用内切换词库变化，删除卡片时自动清理。
- 1.3 已放置的旧卡片无配置记录，继续跟随应用内当前词库，行为不变。

### 兼容性

- 数据库结构不变（仍为 v3），1.3 数据直接沿用，无需迁移。
- 权限集合不变：`POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`，**无 INTERNET**。
- 导入格式、备份 schema（2~3）、包名 `com.ciyi.app`、release debug 签名均不变。

### 测试

- 单元测试 51 → 61：新增到期分桶（6）与拼写判定（4）。
- 模拟器实测：1.3 → 1.4 覆盖升级不丢数据；到期预览、拼写练习全流程、搜索历史/最近查看、小组件配置与逐卡片词库固定均按预期工作。

## 1.3.0 (4) — 2026-11-14

### 深色模式

- 抽屉新增「外观 → 界面主题」：跟随系统 / 浅色 / 深色，选择持久化在 `theme_mode`。
- 整套色板（背景、卡片、文字三级、分隔线、强调色、开关、标签、弹窗）双套实现，通过 CompositionLocal 注入，既有调用点无需改动。
- 状态栏与导航栏图标明暗随主题同步；主题只影响本机外观，不写入备份。

### 横屏 / 宽屏 / 大字号

- 取消竖屏锁定，`configChanges` 覆盖方向、屏幕尺寸、uiMode、density、fontScale，旋转不重建学习状态。
- 横屏（宽 > 高）时单词卡改左右双栏：左列单词与音标，右列释义可滚动；竖屏维持原单栏布局。
- 宽屏内容居中限宽 600dp；顶栏、抽屉行、评分区等固定高度改为最小高度，系统 1.3× 字号下不裁切。

### 收藏词

- 数据库 v2 → v3：新增 `bookmarks(lexicon_id PK, created_at)` 与 `idx_bookmarks_created`，旧数据与 `*_v1_backup` 表不受影响。
- 词条详情右上角星标收藏 / 取消；抽屉「收藏词」按收藏时间倒序列出当前词库收藏，可在列表直接取消。
- 收藏随 JSON 备份导出与恢复（schema 3）；v2 备份仍可恢复，收藏按空处理。

### 桌面小组件

- 新增「词忆 · 今日复习」卡片：显示当前词库待复习数与今日已复习数、词库名与核心词口径，点按打开应用。
- 评分、切换词库、导入、恢复、切换主题后立即刷新；系统周期刷新 30 分钟。
- 卡片配色随应用主题切换浅色 / 深色背景；未新增任何权限。

### 兼容性

- 数据库 v2 → v3 增量迁移，1.2 数据直接沿用；备份 schema 升到 3，仍接受 2。
- 权限集合不变：`POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`，**无 INTERNET**。

## 1.2.0 (3) — 2026-11-14

### 学习统计

- 新增统计页：连续学习天数、最长连续、今日新学/复习数、已掌握词数（复习间隔 ≥ 21 天）。
- 30 天复习热力图，按当天复习条数分四档深浅；30 天三档自评分布。
- 统计口径跟随当前词库与「只学核心词」开关，页脚注明计算方式。

### 搜索与词条详情

- 顶部新增搜索入口：按单词前缀、包含或中文释义检索，可切换「全部词库」。
- 排序为完全匹配 > 前缀 > 包含，同分时当前词库优先、短词优先。
- 词条详情页：音标（含发音按钮）、词性、释义、例句与翻译、词根助记、所属词库、学习进度与最近 8 次评分。
- 搜索使用索引前缀查询 + 包含回退，不引入 FTS 依赖，数据量下响应稳定。

### 每日上限与本地提醒

- 每日新词上限（不限 / 10 / 20 / 50）与复习上限（不限 / 50 / 100 / 200），按 `review_log` 当天记录实时计算。
- 达到上限时当天不再出现对应卡片，空状态页提示「今日新词已达上限 N 个，明天再来」。
- 每日提醒：`AlarmManager.setInexactRepeating` + 通知渠道，不接入 WorkManager 或任何云推送。
- 提醒时间 08:00 / 12:30 / 20:00 / 22:00；开机广播后自动恢复；Android 13+ 首次开启时申请 `POST_NOTIFICATIONS`。
- 新增权限仅 `POST_NOTIFICATIONS` 与 `RECEIVE_BOOT_COMPLETED`，**仍未申请 INTERNET**。

### 难词处理

- 复习阶段遗忘 ≥ 8 次的词进入「难词处理」列表。
- 降低难度：EF −0.25（下限 1.3）、间隔改为 1 天、立即到期、遗忘次数清零。
- 重置：删除该词进度，回到新词状态（复习历史仍保留在 `review_log`）。
- 忽略：从列表隐藏，记录在设置中，可一键恢复。

### 词库管理与导出

- 自定义词库可重命名（内置词库不可改名）。
- 新增「导出当前词库 CSV」：12 列（单词、音标、词性、释义、例句、例句翻译、助记、state、interval_days、reps、lapses、due_at），UTF-8 BOM + RFC4180 转义，可直接用 Excel 打开并原样重新导入。

### 兼容性

- 数据库结构未变（仍为 v2），1.1 数据直接沿用，无需迁移。
- 导入格式保持向后兼容：CSV / JSON / TXT 与 7 列 TSV 均可继续导入；导出的 CSV 多出的进度列在重新导入时被忽略。
- 包名仍为 `com.ciyi.app`；release 继续使用 debug 签名产出可安装 APK。

### 测试

- 单元测试 41 → 46：新增 CSV 转义/往返导入（3）、搜索归一化与 LIKE 转义（2）。
- 模拟器实测：统计、搜索、详情、难词三种操作、每日上限、提醒通知、重命名、CSV 导出（含 BOM 与表头）。

## 1.1.0 (2) — 2026-11-14

### 数据模型

- 数据库升级到 v2：`lexicon`（全局去重词条）+ `banks` + `bank_words(bank_id, lexicon_id, ord)` + `progress(lexicon_id)` + `review_log(lexicon_id)`。
- v1 数据增量迁移：同词条合并（保留字段更完整的一条）、跨词库进度取复习次数最多且到期更晚的一条、复习记录全部重映射保留；旧表改名为 `*_v1_backup`，不删除。
- 同一个词在多个词库共享进度；「熟词」在四级标记后，六级不再作为新词出现。

### 词库

- 内置四个词库扩充：四级 3,846、六级 5,434、考研 4,800、雅思 5,078，去重并集 7,826 词。
- 词条分层：核心词 1,500 条（全部含音标、词性、释义、例句、翻译），其余为扩展词条；每个词库核心词均超过 1,000。
- 数据来源 ECDICT（MIT）与 Tatoeba（CC-BY 2.0 FR），附许可原文与 `THIRD_PARTY_NOTICES.md`；缺失例句/音标的词条留空，不编造内容。
- 词库以 `assets/packs/` 包形式分发，带 manifest（版本、词数、核心词数、SHA-256）与校验脚本；版本变化时自动重新导入。
- 新增「只学核心词」开关，新词与复习只取 `tier=1`。

### 学习

- 标记后 5 秒内可撤销，撤销栈最多 20 步，落盘保存，重启后仍有效。

### 备份

- JSON 导出：含词库、进度、复习记录与设置，带 schema 版本与 SHA-256 校验。
- 恢复前预览：支持合并 / 替换，事务写入，失败回滚；恢复前自动快照。
- 自动快照：重置、删除词库、恢复前写入 `files/backups/`，保留最近 3 份。

### 发音

- 系统 `TextToSpeech` 离线朗读，不申请 INTERNET 权限。
- 语速 0.7× / 1.0× / 1.2×，设置在抽屉「发音」区。
- 引擎缺失或英语语音数据未安装时隐藏发音按钮，并在设置中显示具体原因，不影响刷词。

### 兼容性

- 导入格式保持向后兼容：CSV / JSON / TXT 与 7 列 TSV 均可继续导入。
- 包名仍为 `com.ciyi.app`；release 继续使用 debug 签名产出可安装 APK。

### 测试

- 单元测试 19 → 41：新增 v1→v2 迁移、备份编解码、撤销栈、词库包解析、UTF-8/GBK 解码等用例。
- 修复 manifest 格式版本字段（应为 2，误写为 3），重新生成词库包并通过校验。

## 1.0.0 (1) — 2026-11-13

- 首个版本：整屏卡片刷词、三档标记、SM-2 复习、四个 200 词内置词库、自定义导入、抽屉设置。
