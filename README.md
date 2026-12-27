# 词忆 ciyi

离线优先的 Android 背单词应用。整屏拟物单词卡片：认识就上滑，不认识轻点选档，左滑翻面看释义，上滑才记分；内置四级词库，六级 / 考研 / 雅思可在应用内下载（新增词库无需更新 App；共 7,826 个去重词条，其中 1,500 个核心词全字段完整），SM-2 / FSRS-5 间隔重复，系统离线发音。学习数据保存在本机；1.29.0(90) 起仅为词库包下载（91 起另含应用更新）经白名单主机 HTTPS GET 获取公开清单/二进制，不上传任何学习数据。

- 包名：`com.ciyi.app`
- 当前交付：`1.30.0 (93)`（设置页重设计）：抽屉只留「设置」入口 + 可自定义「常用设置」侧边栏（默认 6 项：界面主题/进入时隐藏释义/只学核心词/主动提醒/朗读速度/今日达标词数；上限 8、简短控件白名单、增删/▲▼排序/恢复默认/空态、改动自动保存）与 词库/学习工具/数据操作 导航；设置详情页保留全部 11 组 62 项 + 搜索/快速配置/备份卡/应用更新卡/统计入口（分组顺序按方案重排）；`drawer_quick_settings` 本机 prefs 不进备份。**93 与 86–92 同一专用 release 证书**（SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`），92→93 可 `install -r` 覆盖保留数据。权限仍 6 项不变、DB v15、备份 schema 13、包名与排期/评分口径不变；云同步骨架休眠不激活（暂缓）。测试：JVM **139 套件 / 1306 用例，0 失败、0 错误、0 跳过**。
- 正式产物：[ciyi-1.30.0-93-release-07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc.apk](dist/ciyi-1.30.0-93-release-07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc.apk)（**9,887,986 字节**，SHA-256 `07ca8cebefa9d0cee258b8706050482b1ec6b81ef72ea766468dabe09b9d84cc`，非 debuggable、权限 6 项，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`）。
- 上一版 1.29.2(92) 已发布正式件（Release v1.29.2-92，QA 已验 137 套件 / 1296 用例）：[ciyi-1.29.2-92-release-269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01.apk](dist/ciyi-1.29.2-92-release-269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01.apk)（**9,871,598 字节**，SHA-256 `269dc6bcd153b98dfadc3086314866e0ae9e6564fc11d5ded01b821e5b47df01`，非 debuggable、权限 6 项，专用 release 证书同上）。
- 上一版 1.29.1(91) 已发布正式件（Release v1.29.1-91，QA 已验 133 套件 / 1277 用例）：[ciyi-1.29.1-91-release-394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034.apk](dist/ciyi-1.29.1-91-release-394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034.apk)（**9,855,218 字节**，SHA-256 `394fb94f4f9fb10d7555869f915fad1250a4063a8b419ffe1c67cbe4a51d1034`，非 debuggable、权限 6 项含 `INTERNET`/`REQUEST_INSTALL_PACKAGES`，专用 release 证书同上）。
- 上一版 1.29.0(90) 已发布正式件（Release v1.29.0-90，QA 已验 132 套件 / 1270 用例）：[ciyi-1.29.0-90-release-274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e.apk](dist/ciyi-1.29.0-90-release-274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e.apk)（**9,854,762 字节**，SHA-256 `274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e`，非 debuggable、权限 5 项含 `INTERNET`，专用 release 证书同上）。
- 上一版 1.28.12(89) 已发布正式件（Release v1.28.12-89，QA 已验 127 套件 / 1255 用例，不重发）：[ciyi-1.28.12-89-release-3eb401836bf634a459888343dda2f228f42a2c16b4453042610c136ecb60dc0b.apk](dist/ciyi-1.28.12-89-release-3eb401836bf634a459888343dda2f228f42a2c16b4453042610c136ecb60dc0b.apk)（**10,947,018 字节**，SHA-256 `3eb401836bf634a459888343dda2f228f42a2c16b4453042610c136ecb60dc0b`，非 debuggable、无 `INTERNET`，专用 release 证书同上）。发布澄清：`2ec3cd4f…deb6e`（128/1256）为 F-89-1 修复预备重编，随 1.29.0(90) 出件，不属于 89 重发布。
- 正式产物：[ciyi-1.28.11-88-release-3d482b5a1cf7815af2e2d8b7652c31f26107077d0885f00797e0a5cc47f6a67c.apk](dist/ciyi-1.28.11-88-release-3d482b5a1cf7815af2e2d8b7652c31f26107077d0885f00797e0a5cc47f6a67c.apk)（**10,881,478 字节**，SHA-256 `3d482b5a1cf7815af2e2d8b7652c31f26107077d0885f00797e0a5cc47f6a67c`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`；唯一离线门禁 78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 9m 28s，Lint 0 Error、Kotlin 零警告、14 项负对照通过）。
- 上一版 1.28.10(87)（R1-b 批② + F-86-2）正式产物：[ciyi-1.28.10-87-release-758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced.apk](dist/ciyi-1.28.10-87-release-758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced.apk)（**10,881,478 字节**，SHA-256 `758f3f36baba96fccaa2027d8c6921edd37028e99a93f86299cc37ab81e73ced`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`；唯一离线门禁 78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 8m 25s，Lint 0 Error、Kotlin 零警告、14 项负对照通过）。
- 上一版 1.28.9(86)（专用 release 证书首版，R1-b 批①）正式产物：[ciyi-1.28.9-86-release-f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56.apk](dist/ciyi-1.28.9-86-release-f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56.apk)（**10,881,478 字节**，SHA-256 `f9935cbaaae517f25cf5688a2d7f1d9c8a36e590871a3dadd950dbe2dd505c56`，非 debuggable、无 `INTERNET`，专用 release 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`；唯一离线门禁 78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 7m 13s，Lint 0 Error、Kotlin 零警告、14 项负对照通过）。
- 上一版 1.28.8(85)（debug 证书签名，历史证据）正式产物：[ciyi-1.28.8-85-release-3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b.apk](dist/ciyi-1.28.8-85-release-3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b.apk)（**10,865,094 字节**，SHA-256 `3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b`，非 debuggable、无 `INTERNET`；唯一离线门禁 78 actionable tasks: 78 executed，BUILD SUCCESSFUL in 10m 35s，Lint 0 Error、Kotlin 零警告、14 项负对照通过）；最近一次完整 JVM 为 **115 套件 / 1158 用例，0 失败、0 错误、0 跳过**；1.28 测试范围与一次性真机清单见 [自测报告 补账 R–V](docs/自测报告.md)。
- 1.28.7(84) 正式产物：[ciyi-1.28.7-84-release-24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf.apk](dist/ciyi-1.28.7-84-release-24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf.apk)（**10,865,094 字节**，SHA-256 `24d8d9b5c4f8d8775c7c57ccbc5eede52d77b240fb7e96c8007c52f5f8456bcf`，非 debuggable、无 `INTERNET`）保留为历史证据。
- 1.28.6(83) 正式产物：[ciyi-1.28.6-83-release-8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e.apk](dist/ciyi-1.28.6-83-release-8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e.apk)（**10,865,094 字节**，SHA-256 `8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e`，非 debuggable、无 `INTERNET`）保留为历史证据。
- 1.28.5(82) 正式产物：[ciyi-1.28.5-82-release-36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf.apk](dist/ciyi-1.28.5-82-release-36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf.apk)（**10,865,094 字节**，SHA-256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf`，非 debuggable、无 `INTERNET`）保留为历史证据。
- 1.28.4(81) 正式产物：[ciyi-1.28.4-81-release-04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc.apk](dist/ciyi-1.28.4-81-release-04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc.apk)（**10,865,094 字节**，SHA-256 `04a85430ba77e1a1c2f0fc92309708dbc510aafb3237ef9aac64bc8f7e89f5bc`，非 debuggable、无 `INTERNET`）保留为历史证据。
- 1.28.3(80) 正式产物：[ciyi-1.28.3-80-release-d592e71edc729c6c70611f0d5357ef12bde1646feca3a6091f9d7ea1db90de8e.apk](dist/ciyi-1.28.3-80-release-d592e71edc729c6c70611f0d5357ef12bde1646feca3a6091f9d7ea1db90de8e.apk)（**10,865,094 字节**，SHA-256 `d592e71edc729c6c70611f0d5357ef12bde1646feca3a6091f9d7ea1db90de8e`，非 debuggable、无 `INTERNET`）保留为历史证据。
- 1.28.2(79) 正式产物：[ciyi-1.28.2-79-release-db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97.apk](dist/ciyi-1.28.2-79-release-db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97.apk)（**10,865,090 字节**，SHA-256 `db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97`）保留为历史证据。
- 上一版正式产物 [ciyi-1.23.3-68-release-e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3.apk](dist/ciyi-1.23.3-68-release-e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3.apk)（SHA-256 `e55495e1f3954b0df61eaba455fc16a56bc7d3e36f3e0baa37a1a4857989c8e3`）保留为历史证据。
- 1.28.1(78) 正式产物：[ciyi-1.28.1-78-release-df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9.apk](dist/ciyi-1.28.1-78-release-df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9.apk)（**10,865,094 字节**，SHA-256 `df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9`，非 debuggable、无 `INTERNET`）；上一趟门禁产物 0daf6e80d26333225b716ee0f3c39dd753f8da2a71e23a44463cd156c62351ad 保留为上一趟产物。
- 系统要求：Android 8.0（API 26）及以上；手机与平板均可，支持横屏与系统深色模式
- 技术栈：Kotlin + Jetpack Compose（Material 3）+ 原生 SQLite，无第三方 UI / 词典 / 云服务依赖

## 上一版（1.23.3，历史）

- 完成 18 枚学习徽章、7 类指标、单调解锁身份与独立徽章墙。解锁记录进入数据库 v11 与备份 schema 10；支持 MERGE／REPLACE、旧备份重投影和未知未来徽章保留。徽章默认只在墙内展示，不新增自动弹窗、通知或音效，个人挑战既有的一次性恭喜保持不变；无新增权限或 `INTERNET`。
- 模拟器已验证两入口与返回链、空态、部分进度、筛选、挑战来源、18/18 全解锁、两倍字号、横屏与窄屏；独立复核 **22/22**，9 项负对照全部成立，数据库与偏好已逐字节恢复。1.23 阶段一次性真机清单见 [自测报告 §69](docs/自测报告.md#69-123-徽章目录持久化与徽章墙阶段收口2026-11-28)；真机升级、恢复、TTS、通知与系统电源／时间边界仍记 **not-run**。

## 更早（1.17.0 撤销凭据逃生口，不代表 1.17.6 重跑）

- 抽屉「撤销上一次标记」失败时不再死循环：副标题直接说明失败原因，其下追加一行「放弃这条撤销」，只把这条撤不掉的栈顶凭据移出撤销栈。学习事件、评分、复习记录与排期一行都不动。
- 该入口是上下文的：没失败过就不出现，撤销栈空时整行消失；放弃后栈里其余凭据仍可正常撤销。反馈文案「已放弃「X」的撤销凭据，学习记录未改动」。
- 守卫拒绝时整笔事务回滚，凭据仍留在栈上，这是既有安全设计而非本轮改动；本轮只补出口，不做自动清栈，也不主动清理栈中其余凭据。
- DB 仍 v10、备份仍 schema 9，设置键数不变（完整备份 31 键 / 自动快照 20 键）；撤销栈本就不进备份，因此放弃动作不影响任何备份内容。无新增权限、无 `INTERNET`，不改排期算法、不新增提醒。
- 全量门禁 76 个任务全部执行，38 套件 / 422 用例（新增 1 条放弃栈顶用例）通过，无 Kotlin 警告；变异对照把 `UndoStack.pop()` 改成「返回但不删行」后 4 条用例失败，证明新用例有效。故障注入、升级前后数据库与偏好对比、未运行项见 [自测报告 §18](docs/自测报告.md#18-117-撤销凭据逃生口2026-11-17)。本轮不新增挑战玩法、义项模型、会话备份或分层调度。

## 发布门禁（1.21.2，历史）

- **唯一入口**：[build-apk.sh](build-apk.sh) 与 [build-apk.bat](build-apk.bat) 都委托 [release-gate.cjs](tools/release-gate.cjs)；Windows 下直接调用 JDK 的 `java`，不再经过 `cmd.exe` 启动 `.bat`。
- **不可绕过的核心腿**：固定 `--rerun-tasks --no-daemon`，要求测试、Lint、release 三项任务实际执行；只接受 `--offline`、`--stacktrace`、`--warning-mode=all`，拒绝 `-x` 等跳过参数。
- **完整性身份**：校验 Wrapper JAR 固定哈希与 Gradle 分发 SHA-256；回读 APK 包名、版本、权限、debuggable 和签名证书；测试 XML 与 Lint XML 必须是本轮新产物。
- **Lint 修复**：API 27 导航栏属性只放在 `values-v27`；统计拼写正确率改用 Compose 可观察 Locale。数据库、备份 schema、权限与学习行为不变。

## 上一版（1.21.1，历史）

- **可回滚源码基线**：本地 Git 仓库仅覆盖 `A:/projects/ciyi`，基线提交 `96e609b`；构建产物、本机 SDK 配置、密钥与审计证据均未跟踪。
- **独立 release 字节**：54／1.21.1，10,488,182 字节，SHA-256 `ae18d61bcf4522482dc60b6c17219a83e8c2307ac4ed5028de8f11863849cd4f`；非 debuggable、无 `INTERNET`，签名证书与本机 debug.keystore 一致。
- **证据边界**：57 套件 / 601 用例全量重跑通过；Lint 的 2 条既有错误当时未修，因此该版不宣称完整发布门禁通过，也未做真机验收。

## 上一版（1.20.6，历史，不代表 1.21.2 重跑）

- **同一事件不同时长不再静默合并**：[WordRepository.kt](app/src/main/java/com/ciyi/app/data/WordRepository.kt#L1457) 与 [LearningJournal.kt](app/src/main/java/com/ciyi/app/data/LearningJournal.kt#L147) 都比较 `event_key` 对应事件的原始 `duration_ms`；不同就拒绝本次合并，并提示可改用替换恢复。
- **事件与评分日志一一对应**：日志重映射会预留本次恢复已使用或已绑定的日志 ID，同元组的第二条事件拿到另一条日志，不再争抢 `learning_events.log_id` 的唯一键。旧版没有事件源的日志允许匹配本机已绑定日志，避免重复插入。
- **损坏数据在预览前拒收**：[BackupCodec.kt](app/src/main/java/com/ciyi/app/data/BackupCodec.kt#L162) 校验词库、词条、词库归属、进度、复习日志、卡片夹与旧收藏的引用和业务键；悬空引用、重复 ID/词头/组合键不再被静默跳过或折叠。
- [门禁](output/audit123/full-gate-build.log)出货趟 `--rerun-tasks` **57 套件 / 601 用例（+3）0 失败、0 错误、0 跳过**、44 个任务全部执行；定向 **53/53**。[变异对照](output/audit123/mutation-red-final.log)去掉两条守卫后指定两例失败，还原复绿。[独立核验](output/audit123/verification-green.json)汇总了修复前红测与修复后设备绿测。
- 件 [ciyi-1.20.6-dev.apk](dist/ciyi-1.20.6-dev.apk) 14,439,352 字节、SHA-256 `97bb4771687bb446179ea70fb58582e1d39d6f87e6690c1376792346c27ca6f7`；53／1.20.6、无 `INTERNET`；DB v10/schema9 不变。设备：正常备份无变化、时长冲突拒绝且无变化、单/双事件与日志一一对应、旧版日志不重复、悬空引用预览前拒绝、真实 schema 2 备份可预览。最终 db/prefs 为 `4b59e505…` / `8867898e…`，全表逻辑相同、夹具已清。见 [自测报告 §60](docs/自测报告.md#60-1206-备份合并语义边界审计与修复2026-11-25round-123124)。
- **恢复决策剩余边界补测（无源码改动）**：同一 APK 上完整 REPLACE、个人内容两种选择、陈旧选择重确认、拼写冲突回滚均通过；6 份快照各核对 11 组表、13 张稳定帧、3 个负对照见 [独立核验](output/restore125/verification.json) 与 [自测报告 §61](docs/自测报告.md#61-1206-恢复决策剩余设备边界核验2026-11-25round-125127无源码改动)。未发现新应用缺陷，因此不升版本；自动快照进程死亡／断电仍未测，首次清单是否曾有第三份更旧快照被轮转保留取证限制。
- **抽屉词库段与词组空格补测（无源码改动）**：同一 APK 上「词库」段收起后关闭重开仍收起；`take off` 的应用内键盘错拼、空格键、重试、成功与总结全路径通过，系统输入法五阶段隐藏，学习表零变化。12 张稳定帧、7 个变异负对照见 [独立核验](output/notrun126/verification-r7-r5.json) 与 [自测报告 §62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动)。既有学习会话计时副作用单独记录，未隐藏；设备基线、Downloads 与现存原始快照已恢复。

## 上一版（1.20.5，历史，不代表 1.20.6 重跑）

- 拼写页改用**应用内 QWERTY 键盘**（决策核 [SpellKeyboard.kt](app/src/main/java/com/ciyi/app/core/SpellKeyboard.kt)）：26 键 + 删除 / 空格 / 检查，不抢焦点、系统输入法不弹，杜绝候选条提示答案；「使用系统输入法」可切回旧行为。字母格整行居中，换行行尾画 `‐`（[SpellCells.kt](app/src/main/java/com/ciyi/app/core/SpellCells.kt)）。
- 拼写设置新增「进入拼写自动朗读」「使用系统输入法」并进备份；自动朗读走 `speakWord(quiet = true)`，没有引擎时不再刷「语音引擎初始化失败」。抽屉「拼写」段此前的误吞项（调度算法、新词与复习配比、每日上下限）归位到「学习」段。
- [门禁](output/fix121/ship4.log)出货趟 clean + `--rerun-tasks` **57 套件 / 598 用例（+9）0 失败**、`w:`／`e:` 均 0（[count121.cjs](output/fix121/count121.cjs)）；三组变异（去空格键 / 封顶失效 / perRow 不夹底）转红后还原。件 [ciyi-1.20.5-dev.apk](dist/ciyi-1.20.5-dev.apk) 14,439,352 字节、SHA-256 `640177292f79f703e8ca52922421989902771a4f81db8a6c9545b46cd594f42b`；52／1.20.5、无 `INTERNET`；DB v10/schema9 不变（包体涨 3.95 MB 来自构建脚本里 debug 的 ui-tooling，非本轮代码）。设备 r10 趟：26 键在位且 IME 收起、点字母进格、错→「正确拼写 although」→重新拼写→「拼对了」、换行连字符取到节点 bounds、系统输入法往返三项全 true；朗读出声与词组空格路径在当轮 not-run，后者已由 1.20.6 的 [§62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动) 补测关闭。见 [自测报告 §58](docs/自测报告.md#58-1205-拼写页应用内键盘格子排版与拼写设置2026-11-25round-121)。

## 更早（1.20.4，历史，不代表 1.20.6 重跑）

- 抽屉折叠：`DrawerSection`（组头 + `AnimatedVisibility(expandVertically/shrinkVertically)`）包裹原有 10 个段落，段内控件零改动；`SectionLabel` 删除。状态逻辑 [DrawerSections.kt](app/src/main/java/com/ciyi/app/core/DrawerSections.kt)（encode/decode/toggled），偏好键 `drawer_sections` 不进备份。
- 语义要点：**没存过**＝默认只展开「词库」（导航入口）；**存过但为空**＝用户主动全收起；未知段名丢弃且**不回落默认**（否则收起的段会自己弹开）。
- [门禁](output/fix120/ship.log)出货趟 `--rerun-tasks` **55 套件 / 589 用例（+7）0 失败**、`w:`／`e:` 均 0、76/76 实执行（[count120.cjs](output/fix120/count120.cjs)）；`DrawerSectionsTest` 7 例，变异（折叠失效）转红。件 [ciyi-1.20.4-dev.apk](dist/ciyi-1.20.4-dev.apk) 10,488,186 字节、SHA-256 `48060180eb95f755b82d384c1433b69339dea2d28c0edb839dbbe93458a4f2a8`；51／1.20.4、无 `INTERNET`；DB v10/schema9 不变。设备：50→51 逐表逻辑全等；三条断言通过（[default-f.json](output/fix120/default-f.json)），「收起词库段」在当轮 not-run（组头语义被 uiautomator 合并到子节点导致多命中，属量具；与展开同路径且用例覆盖），已由 1.20.6 的 [§62](docs/自测报告.md#62-1206-抽屉词库段与含空格词组设备补测2026-11-25round-128131无源码改动) 补测关闭。收场按字节还原基线。见 [自测报告 §57](docs/自测报告.md#57-1204-抽屉分组折叠2026-11-25round-120)。

## 更早（1.20.3，历史，不代表 1.20.6 重跑）

- B 卡面版：翻转按**累计半圈数**旋转（左滑 +1 / 右滑 −1），决策与奇偶抽成 [CardGestures.kt](app/src/main/java/com/ciyi/app/core/CardGestures.kt)；右滑语义分层——背面右滑回正面、正面右滑开抽屉（卡片不翻）。
- 竖屏背面从**常开** `verticalScroll` 换成与横屏同构的 `OverflowColumn`（只有内容真高出盒子才滚）：常开滚动列会先吃掉竖向拖拽，这就是你实测「背面要滑很长一段」的机制。顺带撤掉背面底部为旧提示条留的 92 dp。
- 提示与反馈：卡面中部常驻说明、底部常驻 caption、白色撤销 pill 全部撤除；改为首次提交之前显示一次（本机偏好 `gesture_hint_seen`，提交时置位）。撤销只剩抽屉「撤销上一次标记」；底部仍保留全局消息通道。词头区改两行——词性并入音标行（`prep. · /əˈgeinst/ · 发音`）。
- [门禁](output/fix119/ship3.log)出货趟 `--rerun-tasks` **54 套件 / 582 用例（+6）0 失败**、`w:`／`e:` 均 0、76/76 实执行（[count119c.cjs](output/fix119/count119c.cjs)）；`CardGesturesTest` 6 例，变异（方向被忽略＝修复前行为）转红。件 [ciyi-1.20.3-dev.apk](dist/ciyi-1.20.3-dev.apk) 10,471,802 字节、SHA-256 `2310ede0e1986114ca7ab71e667d1cbe96b839a100243ab5912bced6a30300e9`；50／1.20.3、无 `INTERNET`。设备：49→50 逐表逻辑全等；手势四条真机断言通过（[gestures-g.json](output/fix119/gestures-g.json)）；**背面行程 A/B 数字记 not-run**（六次 fling 正反面都没推进页面，该会话疑已在队尾），不宣称量化改善。 → round #122 已补测并关闭：匀速慢拖（1900 ms、起点 0.82 屏高）下正反两面最小提交行程同为 1200 px（600/900 各 0/3、1200 各 3/3，250 px 对照不推进），1.20.5 上「背面更长」不复现，见 [自测报告 §59](docs/自测报告.md#59-补测背面提交行程-ab-与恭喜弹窗设备腿2026-11-25round-122无源码改动)。见 [自测报告 §56](docs/自测报告.md#56-1203-卡面手势跟手右滑分层与背面行程2026-11-25round-119)。

## 更早（1.20.2，历史，不代表 1.20.6 重跑）

- A 外壳版第一半：**统一顶栏**。新增 [AppTopBar.kt](app/src/main/java/com/ciyi/app/ui/AppTopBar.kt)——单行 `[菜单][刷卡|拼写 段控][库名][搜索/统计/导入]` + 2 dp 细进度轨（点按区 14 dp、`contentDescription="进度详情"`）；轨上不写数字，点开设「进度」详情对话框（你裁定的形态）。刷卡页原来的两行头部（119 行）与拼写页的 `Row(min 62dp)` + 全宽 `LinearProgressIndicator` + 「选项」按钮一并撤掉。
- 拼写四个开关（显示单词长度 / 提示首字母 / 拼对后自动下一词 / 拼错后需重新拼对）搬进抽屉新增「拼写」段，与每日目标、挑战同构；`SpellOption` 与旧对话框删除。分数与详情文案抽成 [TopBarInfo.kt](app/src/main/java/com/ciyi/app/core/TopBarInfo.kt)。
- **设备腿抓到我自引入的缺陷**：库名放在段控与图标之间且不封顶宽度 ⇒ 拼写页标签更长把三个图标左推，同一槽位跨模式坐标不同（正是这次要消灭的问题）。修法：`widthIn(max = 110.dp)` + 省略号（[AppTopBar.kt:91](app/src/main/java/com/ciyi/app/ui/AppTopBar.kt#L91)），拼写页标签退回只显示库名。复跑后 7 个槽位在两模式逐位相同。
- [门禁](output/fix118/ship2.log)出货趟 `--rerun-tasks` **53 套件 / 576 用例（571+5）0 失败**、`w:`／`e:` 均 0、76/76 实执行（[count118b.cjs](output/fix118/count118b.cjs)）；`TopBarInfoTest` 5 例，变异（去掉分数夹取）转红。件 [ciyi-1.20.2-dev.apk](dist/ciyi-1.20.2-dev.apk) 10,471,798 字节、SHA-256 `7ef61d7442a4b09944393b936f440133a1251b7a0e2e1a61c5afa77c55aa4610`；49／1.20.2、无 `INTERNET`；DB v10/schema9 不变。设备证据：详情对话框两模式内容、拼写栏无「选项」、抽屉四开关、横屏词头盒 `[417,366,1791,498]` 完整在视口内（§32.4）。工装教训三条：腿开头必须 `rotate('0')` 归位（上一趟可能留在横屏）、长列表文本要跨帧累加、坐标断言要带实际值。收场按 WAL 口径还原回基线。见 [自测报告 §55](docs/自测报告.md#55-1202-统一顶栏与拼写设置入抽屉2026-11-25round-118)。

## 上一版（1.20.1，历史，不代表 1.20.5 重跑）

- 你裁定的「弹窗恭喜一下」落地，并把它纳入克制边界的新表述：**除挑战达成那一刻的一次性恭喜外不弹窗**。对话框复用既有 `ConfirmDialog`（[AppRoot.kt:340](app/src/main/java/com/ciyi/app/ui/AppRoot.kt#L340)）：标题「挑战达成」、正文给天数窗口/实际不同单词数/目标/达成日期、按钮「知道了」；不通知、不音效、无自动续期提示、无分享、不催不比较。
- 一次性怎么保证：判定抽成 [core/Congratulations.kt](app/src/main/java/com/ciyi/app/core/Congratulations.kt)——身份 = `起始日/天数/目标词数`，达成且身份与上次已恭喜的不同才弹；`acknowledgeChallengeCongrats`（[MainViewModel.kt:979](app/src/main/java/com/ciyi/app/ui/MainViewModel.kt#L979)）把身份写进本机偏好 `challenge_congrats_seen`（**有意不进备份**，与 goal_policy/time_goal/challenge_start_day 同口径）。同一份挑战之后不再打扰；换窗口或换目标算新挑战。`expired` 不单独判（其定义就是未达成且已过窗口）。
- [门禁](output/fix117/ship.log)出货趟 `--rerun-tasks` **52 套件 / 571 用例（+6）0 失败**、`w:`／`e:` 均 0、76/76 实执行（[count117.cjs](output/fix117/count117.cjs)）；`CongratulationsTest` 6 例，变异（去掉「与上次相同」）转红、还原复绿。件 [ciyi-1.20.1-dev.apk](dist/ciyi-1.20.1-dev.apk) 10,471,802 字节、SHA-256 `8fde3ad8818056818864c699a8604d35a5cbe3abf4f58220dc02954947ed10e7`；48／1.20.1、无 `INTERNET`；DB v10/schema9 不变。**真机弹窗记 not-run**：预置 prefs 想绕开不稳的 Compose Switch，但 `install -r` 会因挂件回调把进程拉起并缓存 SharedPreferences，改文件被绕过；工装正路（临时 disable 挂件 provider，或把开关做成可 bounds 命中的控件）记在 §54.3 待办。收场 db/prefs 按字节还原、Downloads 全等。见 [自测报告 §54](docs/自测报告.md#54-1201-挑战达成一次性恭喜弹窗2026-11-24round-117)。

## 上一版（1.20.0，历史，不代表 1.20.5 重跑）

- 你裁定的「做成可配置档」落地：抽屉「学习」段新增 **重现强度**（[CiyiDrawer.kt:304](app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt#L304)）。`按张数` 为默认且逐字沿用 `RepeatPlan`（生词 3 张 / 模糊 8 张）；`按分钟` 用 FSRS 官方默认 learning 步长（生词 1 分钟、模糊 10 分钟、熟词不重现，[TimedRepeat.kt:21](app/src/main/java/com/ciyi/app/core/TimedRepeat.kt#L21)）。
- 机制：时间档不插队，只记到点时刻；翻页时 `flushTimedRepeats`（[MainViewModel.kt:597](app/src/main/java/com/ciyi/app/ui/MainViewModel.kt#L597)）把已到点的排到当前张之后。**只活在本会话**（单调时钟）：重建队列、撤销那次评分、改判成熟词都会作废待重现——不跨重启伪造「还没练够」。`repeat_mode` 进 prefs / 备份 settings JSON / 导入回填，缺键按 COUNTS；DB v10、备份 schema 9 不变。
- [门禁](output/fix116/ship.log)出货趟 `--rerun-tasks` **51 套件 / 565 用例（+5）0 失败**、`w:`／`e:` 均 0、76/76 实执行（[count116.cjs](output/fix116/count116.cjs)）；`RepeatPlanTest` 9 例不动且全绿＝默认档零变化的证据。变异对照（`due` 边界改成严格小于）2 条转红、还原复绿。件 [ciyi-1.20.0-dev.apk](dist/ciyi-1.20.0-dev.apk) 10,471,802 字节、SHA-256 `00241a8dc7f3b742a1d131504a5ed75c6eeb2bc7a1d8a1a1e5f4a81b5be25780`；47／1.20.0、无 `INTERNET`。设备：46→47 覆盖安装 prefs 不变 + 除 study_resume 外逐表逻辑全等；控件与两档副标题切换实测通过；分钟档实际重现记 not-run（需上滑提交 + 等 60 秒 + 翻页）。见 [自测报告 §53](docs/自测报告.md#53-1200-重现强度可配置档2026-11-24round-116)。

## 上一版（1.19.13，历史，不代表 1.20.5 重跑）

- 三个性能小版本收尾：**开 WAL**（[WordRepository.kt:1813](app/src/main/java/com/ciyi/app/data/WordRepository.kt#L1813) `setWriteAheadLoggingEnabled(true)`，旧库首开转换、持久生效）。收益是读不再被写事务阻塞；代价①多查询一致性不再由单连接串行免费保证 ⇒ 依赖 1.19.11/12 的 `readSnapshot`（顺序不能反）；代价②`-wal`/`-shm` 旁文件 ⇒ 工装 `restore()` 覆盖主库后清旁文件，新增 `checkpoint()`/`journalMode()`，`baseline()` 改记录实际模式。
- **核验口径变化（重要）**：切 WAL 重写库文件头（实测 `4b59e505…`→`a8fb84e2…`），跨 journal-mode 不能比 raw 字节；本版升级核验 = prefs raw 相等 + 除 study_resume 外逐表逻辑全等。
- 真机腿 [wal115.cjs](output/fix115/wal115.cjs)：升级后 `journal_mode=wal`、旁文件在场；重命名自定义词本的真实写入走 -wal、`wal_checkpoint(TRUNCATE)` 后进主库；清旁文件还原后 db/prefs raw 回基线、16 表 27,626 行。腿坑已修：`ls` 不存在旁文件返回非零会抛（改 test -e）；上趟遗留 WAL 库会让 pre 断言失败（脚本开头先还原）。
- [门禁](output/fix115/ship.log)出货趟 `--rerun-tasks` **50 套件 / 560 用例 0 失败**、`^w:`／`^e:` 均 0、76/76 实执行（[count115.cjs](output/fix115/count115.cjs)）；WAL 属 Android 侧行为，不新增 JVM 假用例。件 [ciyi-1.19.13-dev.apk](dist/ciyi-1.19.13-dev.apk) 10,471,798 字节、SHA-256 `ab10e7fa2bd47c700a6cd0069c9f9a8f506aee4706e0e15196186c15d1ba0559`；46／1.19.13、无 `INTERNET`；DB v10/schema9 不变。not-run：读并发延迟数字、WAL 模式 apkg 只读打开、降级回旧 APK。见 [自测报告 §52](docs/自测报告.md#52-11913-开-wal读不再被写事务阻塞2026-11-24round-115)。

## 上一版（1.19.12，历史，不代表 1.20.5 重跑）

- 三个性能小版本的第二个，与 §50 同形态：`StatisticsStore.report` 的多条查询收进 `db.readSnapshot`（Android 侧 `beginTransactionNonExclusive`）。缺口在于 VM `loadStats` 虽持 `markMutex`，但**锁外仍有写入**（逐包导入不在锁内），能插进报告两条查询之间拼半份报告。`coverage()`/`lifetimeWords()` 在报告内自然同快照，单独调用时各自单查询本就原子；`require` 抛错也经 finally 释放快照。
- [门禁](output/fix114/ship.log)出货趟 `--rerun-tasks` **50 套件 / 560 用例（+2）0 失败**、`^w:`／`^e:` 均 0、76/76 实执行（读数 [count114.cjs](output/fix114/count114.cjs)）。`StatisticsSnapshotTest` 用真 SQL 夹具记录每次 query 的快照深度：全部 >0 且结束归零；非法参数抛错后深度仍 0。变异去包装只打红那条。件 [ciyi-1.19.12-dev.apk](dist/ciyi-1.19.12-dev.apk) 10,471,802 字节、SHA-256 `068b30ad927abc21795c6adc06706f8b4145b33d2cf98b5da148530533b65841`；45／1.19.12、无 `INTERNET`；DB v10/schema9 不变。覆盖安装 44→45 字节不变；统计页 UI 无变化，真机另跑腿记 not-run。夹具坑：统计类夹具必须带 `MigrationV2.CREATE_V2`，否则 `no such table: banks`。见 [自测报告 §51](docs/自测报告.md#51-11912-统计报告收进只读快照2026-11-24round-114)。

## 上一版（1.19.11，历史，不代表 1.20.5 重跑）

- 用户批的三个性能小版本之一。§46 的 UNKNOWN「`exportPack` 是否自开读事务」查实为**没有**，且 VM 侧不在 `markMutex` 内：两条查询之间可被评分/导入插入，导出「库信息 t1 + 词行 t2」的拼盘。修法三层：`JournalDatabase.readSnapshot`（默认直通，内存夹具零改动）→ `AndroidJournalDatabase` 覆盖为 `beginTransactionNonExclusive` → 取数抽成 [PackExportStore](app/src/main/java/com/ciyi/app/data/PackExportStore.kt)；`WordRepository.exportPack` 委托、VM 补锁。
- 顺带修潜伏崩溃：NULL 列直传 `PackRow` 非空字段，`PackExchange.row` 的 `replace` 当场抛，用户只见「导出失败，请重试」；现文本列兜空串、tier 兜 2。
- [门禁](output/fix113/ship.log)出货趟 `--rerun-tasks` **49 套件 / 558 用例（+4）0 失败**、`^w:`／`^e:` 均 0、76/76 实执行（读数 [count113.cjs](output/fix113/count113.cjs)）。`PackExportStoreTest` 4 例用假库记录每次 query 的快照深度，直接证「两次读在同一快照内」；变异 A 去包装只打红那条、变异 B NULL 直传 4 条全红。件 [ciyi-1.19.11-dev.apk](dist/ciyi-1.19.11-dev.apk) 10,471,802 字节、SHA-256 `d280e1203ee30230c83bfc3fa4fd9f970d5489b4f748c8259634149d4f7a4f70`；44／1.19.11、无 `INTERNET`；DB v10/schema9 不变。覆盖安装 43→44 字节不变；导出到文件的真机往返记 not-run（SAF 创建文档流无既有配方）。
- **环境事故与处置**：C 盘 100G 用满剩 316MB ⇒ 模拟器 `FATAL not enough disk space`；我的启动轮询没检测进程死亡白等 5 分钟（量具缺陷已记）。经批准 AVD 迁 `<apps>\android-avd`：`cp -a` 排除 lock → 流式 SHA-256 校验 8 个大文件全等、总字节一致 → `setx ANDROID_AVD_HOME` → A 盘启动成功且 prefs/db 仍在基线 ⇒ 才删 C 盘源，C 盘回 4.6GB。新坑：shell `printf` 把路径 `\a` 转义成响铃致 emulator 退回 ARM 镜像 FATAL；`setx` 经 `cmd /c` 会把引号存进注册表值。见 [自测报告 §50](docs/自测报告.md#50-11911-词库包导出收进只读快照2026-11-24round-113)。

## 上一版（1.19.10，历史，不代表 1.20.5 重跑）

- 关闭 §45.5 里被我记成「UNKNOWN，当前无可达路径」的 D3——**这个判断是错的**：1.19.6 的两级阶梯正好把它开出来了。路径：曾撤销 → 改判改回来（`mark` 的 `wasRevoked=true` 分支）→ 撤一级恢复成「已撤销」并按设计回栈凭据 → 再撤一次撞上 `if (old.revoked) return` 早退，**静默返回、吃掉一份凭据、UI 还提示「已撤销」**，库里一行没动，等于白丢一步撤销额度。
- 改法：早退前加 `check(lastAction(old.audit) != "undoCorrection")`——尾条目是**回档痕迹**才拒绝（消息「这条记录已经撤销过，没有可再撤的评分」），尾条目是 `undo` 的仍是同一次撤销的重试，保持既有幂等无害（老用例不动）。拒绝发生在事务内 ⇒ `pop()` 随回滚撤销、**凭据留在栈里**，接 1.17 就有的抽屉「放弃这条撤销」逃生口；VM 走既有 `undoError`，无新 UI。坏数据按「读不出 action」退回老路，不误报。
- [门禁](output/fix110/ship10b.log)出货趟 `--rerun-tasks` **48 套件 / 554 用例（+1）0 失败**、76/76 实执行（读数 [count1110b.cjs](output/fix110/count1110b.cjs)）。**`^w:` 这轮真抓到东西**：第一趟带 2 条 Kotlin 警告（`optString("action", null)` 推断成 `Nothing?`），改 `opt(...) as? String` 后重跑归零、件重出——构建成功不等于零警告。变异对照摘掉守卫 → 新用例转红、还原复绿。件 [ciyi-1.19.10-dev.apk](dist/ciyi-1.19.10-dev.apk) 10,471,798 字节、SHA-256 `deba0043113ac3146a3726f6f05d41a2c48a26966b6653a7e21424bda582feee`；43／1.19.10、`xmltree` 无 `INTERNET`；DB v10/schema9 不变。设备：42→43 覆盖安装 db/prefs 逐字节不变；**冷启动本身会让 db 漂移（prefs 不变）**这条已写进量具纪律——安装字节断言必须紧跟还原基线之后。真机阶梯路径记 not-run（需上滑提交与抽屉撤销交错）。见 [自测报告 §49](docs/自测报告.md#49-11910-撤销撞上已撤销记录改为明确拒绝2026-11-24round-112)。

## 上一版（1.19.9，历史，不代表 1.20.5 重跑）

- 复习队列与排期读数一致性只读审计（六组配对：取词条件、额度口径、队列去重、改判/撤销后的卡片、到期预览、切库与核心词范围）→ 1 条 DEFECT 成立并修，5 条 BY-DESIGN、2 条 UNKNOWN（其中一条已证否）。缺陷：`state>0` 而 `due_at<=0` 的行在队列/徽标算已到期、7 天预览却不进任何桶；入口是恢复备份时 `due_at` 缺键默认 0 且照收。
- 修法取「补数据入口」而非「放宽读数」：[core/ScheduleRows.kt](app/src/main/java/com/ciyi/app/core/ScheduleRows.kt) 识别该形状并在落库前补成真实时刻（优先 `last_review_at`，否则本次导入时刻）。两个替代方向被明确否掉并写了理由：改预览侧等于给无排期的词承诺日期（既有预览用例故意锁了反面），拒绝这种备份会让老库恢复不了（违反「升级保数据」）。不加列、不动 DB 与备份格式。
- [门禁](output/fix112/ship.log)出货趟 `--rerun-tasks` **48 套件 / 553 用例（+7）0 失败**、`^w:`／`^e:` 均 0、76/76 实执行（读数 [count112.cjs](output/fix112/count112.cjs)）：`ScheduleRowsTest` 5 例 + `StatisticsStoreTest` 2 例**成对**（一条只做缺陷取证：队列数到 1、预览桶合计 0；一条证修复后两侧一致）。变异对照把 `repairedDueAt` 改回原样返回 → 4 条转红、还原复绿。件 [ciyi-1.19.9-dev.apk](dist/ciyi-1.19.9-dev.apk) 10,471,802 字节、SHA-256 `35e24bab42109bf2bcff2b1418dc72aa5ec4f7c056f7b99951c272126c287262`；42／1.19.9、无 `INTERNET`。设备：畸形备份夹具已按 `canonical` 重算校验和并自检「文件里恰好 1 条这种行」，但恢复腿停在 SAF 目录导航（`Show roots` 非唯一命中），**真机取证记 not-run**；夹具已删、启动造成的数据漂移按字节还原回基线。见 [自测报告 §48](docs/自测报告.md#48-1199-复习队列与排期读数一致性2026-11-24round-111)。

## 上一版（1.19.8，历史，不代表 1.20.5 重跑）

- 桌面挂件的刷新并发收敛（承接 §46 里那条「裸线程、无并发收敛」的事实做的小切片，不是新审计线）：`updateAll` 每次调用起一条 `Thread`，而 `refreshBanks()` 在评分提交、切库、改设置三处都会叫它 ⇒ 每提交一张卡起一个线程，先起那次读库早、落地晚就把较新读数盖掉，还做重复渲染；`onUpdate` 自己那条线程是第三个并发源。
- 修复形态：并发收敛抽成可测状态机 [core/RefreshCoalescer.kt](app/src/main/java/com/ciyi/app/core/RefreshCoalescer.kt)（`request` 只在无人持有时放行，否则并成一次补跑；`finish` 决定是否续跑并清排队标记），[CiyiWidget.kt](app/src/main/java/com/ciyi/app/data/CiyiWidget.kt) 走单线程 daemon executor + 合并，渲染异常 `Log.w` 兜住；广播路径交出队列后立即 `pending.finish()`，摆放首帧仍由配置页同步渲染。不开 WAL、不改挂件布局。
- [门禁](output/fix110/ship118.log)出货趟 `--rerun-tasks` **47 套件 / 546 用例（+4）0 失败**、`^w:`／`^e:` 均 0、76/76 实执行（读数 [count118.cjs](output/fix110/count118.cjs)）。变异对照把 `finish()` 改成永不放补跑 → 2 条转红、还原复绿；「排队标记不清」那种变异刻意不测（会让测试里的 `while (finish())` 死循环）。件 [ciyi-1.19.8-dev.apk](dist/ciyi-1.19.8-dev.apk) 10,471,798 字节、SHA-256 `0fbb19960671607e4f4d6c2112bb659034a646d7b8f193391a7a4a02b7356f4d`；41／1.19.8、无 `INTERNET`；DB v10/schema9 不变。设备：40→41 覆盖安装 db/prefs 字节不变；`dumpsys appwidget` 证明确有挂件实例，桌面 `待复习 120 · 今日已复习 0` → 应用内切库后经新队列变 `待复习 95 · 今日已复习 0`；并发覆盖本身不可在设备上精确构造，记 not-run。见 [自测报告 §47](docs/自测报告.md#47-1198-挂件刷新收敛到单线程队列2026-11-24round-110)。

## 上一版（1.19.7，历史，不代表 1.20.5 重跑）

- 并发写与事务边界只读审计（写入路径 × 线程/锁/事务归属，带 `file:line`）。底座事实先立住：全进程只有一个 `SQLiteOpenHelper`、未开 WAL、`journal_mode=delete`，Android 单连接池把 IO 协程、挂件裸线程与主线程**串行化** ⇒ 本进程内不存在撕裂读；备份是逻辑 JSON dump + tmp/fsync/rename，不复制 `.db`。审计给的 3 条候选里 **2 条复核为假阳性、明确不修并留下证据**（`importPack` 判存在后才追加 `maxOrd`，既有 `ord` 不动，且续读存的是逐张卡的 word id；`setDefaultFolder`/`deleteFolder` 的读写同事务）。
- 真修 2 条：**补签**——准入判定原读内存快照、写入在 `markMutex` 之外，名额只剩 1 次时连点两次会各自看到「还剩 1 次」而花超月额度，重算也会与锁内读数交错；现抽成纯函数 [core/MakeupGuard.kt](app/src/main/java/com/ciyi/app/core/MakeupGuard.kt)（五种拒绝去向与文案集中一处），改为锁内现读视图 → 判定 → 写入 → 重算，取消补签同样进锁。**续读恢复**——状态行在锁内取、卡对应的词行与已提交档位在锁外取，会拼出「卡列表来自 t1、档位来自 t2」的自相矛盾视图，现整段收进同一次 `markMutex`。
- [门禁](output/fix110/ship.log)出货趟 `--rerun-tasks` **46 套件 / 542 用例（+9）0 失败**、`^w:`／`^e:` 均 0、76/76 任务实执行（读数 [count110.cjs](output/fix110/count110.cjs)）。变异对照：摘掉月度名额那一支 → `exhaustedMonthRejects` 转红、还原复绿。VM 侧「进锁 + 现读判定」属接线，非 Robolectric 不可 JVM 直测，由走查 + 设备冒烟把关。件 [ciyi-1.19.7-dev.apk](dist/ciyi-1.19.7-dev.apk) 10,471,798 字节、SHA-256 `77b3a5fcf43c0312c3299098056b860ff4eae230b60b8728e91dc67292fb2c3c`；40／1.19.7、`xmltree` 无 `INTERNET`；DB v10/schema9 不变。设备：39→40 覆盖安装 db/prefs 字节不变、抽屉「每月补签次数」段仍在，收场回基线；**连点双花的竞态记 not-run**（设备点击天然串行、无法确定性构造）。见 [自测报告 §46](docs/自测报告.md#46-1197-并发写与事务边界审计与两处修复2026-11-24round-109)。

## 上一版（1.19.6，历史，不代表 1.20.5 重跑）

- 撤销 / 改判 / 重置链路只读审计（五种写入动作 × 落表集合、事务边界、内存态、凭据归属）确证 2 个缺陷，本版全修：**D1** 改判之后再点「撤销」只撤回那次改判（档位回到改判前、记录仍有效），再撤一次才是整条撤销——此前它会删掉 `review_log` 行、把进度退回那次评分之前，今日词数与连续天数一起回退，而提示写的明明是「已更正原记录（撤销）」；**D2** 同档重复提交本来一行都不写，却仍发凭据并搬到栈顶，使「撤销上一次标记」打到很久之前那条记录上，现在只给真写过的标记发凭据。判定抽成纯函数 [core/UndoPlan.kt](app/src/main/java/com/ciyi/app/core/UndoPlan.kt)，回档后把凭据放回栈顶形成两级阶梯；不新增列、不动 DB 与备份格式。
- [门禁](output/fix108/ship.log)出货趟 `--rerun-tasks` **45 套件 / 533 用例（+6）0 失败**、`^w:`／`^e:` 均 0、76/76 任务实执行（读数 [count108.cjs](output/fix108/count108.cjs)）。两趟变异对照：判定恒为整条撤销 → 5 条转红；同档分支谎报已写 → 只打红 D2 那条；还原复绿。既有 `StatisticsStoreTest` 那条「改判后撤销即整条撤销」的期望按两级阶梯改写并加宽。件 [ciyi-1.19.6-dev.apk](dist/ciyi-1.19.6-dev.apk) 10,471,802 字节、SHA-256 `a34449b37bb8d901788db7ed97a7bf6c7654a696e22ef249f9653f58e3dff95d`；39／1.19.6、`xmltree` 无 `INTERNET`；DB v10/schema9 不变。设备：38→39 覆盖安装 db/prefs 字节不变；记录页改判后点抽屉撤销，实读到 `grade` 回 5、`revoked` 仍 0、`review_log` 仍 173、痕迹追加 `undoCorrection`、栈仍留 1 份凭据；**第二级整条撤销记 not-run**（该趟起点是刷词条，BACK 会退出到桌面，第二次开抽屉找不到入口），JVM 覆盖。见 [自测报告 §45](docs/自测报告.md#45-1196-撤销与改判链路两处修复2026-11-23round-108)。

## 上一版（1.19.5，历史，不代表 1.20.5 重跑）

- 统计口径一致性只读审计（12 个计数 × 六维，逐条 `file:line`）确证 3 个缺陷，本版全修：**①** `Challenge.learned` 由「逐日去重词数求和」改为「窗口内词 id 并集」，与四处「不同单词」文案及里程碑并集口径一致；**②** 新增 `DailyGoal.todayStart(now, boundaryHour)`，挂件「今日已复习」与每日新词/复习上限不再硬编码本地零点，分界 4 点档下与抽屉/统计页同一条日切线；**③** `wordIdsByDay` / `activeSecondsByDay` 补 `at <= now` 上界，未来时刻的记录不再只进目标侧而不进统计侧。单一口径源：词数视图由 `wordIdsByDay` 派生，目标与挑战共用同一次读数。顺带删除无调用者的 `totalReviewedToday()`。
- [门禁](output/fix107/ship.log)出货趟 `--rerun-tasks` **44 套件 / 527 用例（+5）0 失败**、`^w:`／`^e:` 均 0、76/76 任务实执行（读数 [count107.cjs](output/fix107/count107.cjs)）。三趟变异对照各只打红对应那条：并集改回求和、分别去掉两条 SQL 的上界、`todayStart` 忽略分界档；还原复绿。件 [ciyi-1.19.5-dev.apk](dist/ciyi-1.19.5-dev.apk) SHA-256 `5d47b2809bc94c70636fb04ac08dc543b70c5de2cc5cf4d2236b1cc3551814ed`；38／1.19.5、无 INTERNET；DB v10/schema9 不变。设备：37→38 覆盖安装 db/prefs 字节不变，刷词条 `今日 0 / 10` == 统计页今日 == SQL 当日去重，收场回基线；本机基线无未来时刻记录、近 30 天无跨天重复（两条负结果），里程碑 UI 对照记 not-run。见 [自测报告 §44](docs/自测报告.md#44-1195-修统计口径一致性2026-11-23round-107)。

## 上一版（1.19.4，历史，不代表 1.20.5 重跑）

- 关闭 1.19.3 审计的三个确证缺陷：**②** `confirmPack` 多包导入逐包 `runCatching`——一个包失败不回滚已成功的、`packing` 必复位不卡死、失败包名进 message；**③** `WordImporter.skipped` 计入去重丢弃行数（与 Apkg 一致）；**⑤** `BackupCodec` 拒绝空/空白 headword 词条行（不再下游抛 Kotlin 英文异常）。至此 §42 的 5 个真缺陷（④①②③⑤）全部关闭。
- [门禁](output/fix101/gate-ship106.log)出货趟 **44 套件 / 522 用例（+2）0 失败**、`w:` 0；变异对照（skipped 不减去重）转红、还原复绿。件 [ciyi-1.19.4-dev.apk](dist/ciyi-1.19.4-dev.apk) SHA-256 `b0d8ff45c40ad7a0e02cb910fa72e40d9a3679eebc5f546d0b4b4965e55368c7`；37／1.19.4、无 INTERNET；DB v10/schema9 不变。②③⑤ 无 UI 变化，设备证据 not-run（JVM+变异把关）。见 [自测报告 §43](docs/自测报告.md#43-1194-修复-confirmpack-skipped-空-headword2026-11-23round-106)。

## 上一版（1.19.3，历史，不代表 1.20.5 重跑）

- 导入/恢复边界健壮性审计（只读、带 file:line）：schemaVersion 过新/过旧、缺/坏 sha256、缺表、空/仅表头文件、畸形 CSV、gzip 炸弹、降级等**均已覆盖**（有价值的负结果）；确证 5 个真缺陷。
- 本版修最严重两项：**④** `BackupCodec` 现要求 banks/lexicon 的 id 为正整数且唯一，重复即 `InvalidBackup`（此前重复 id 会静默把后一个词的 progress/事件错挂到前一个词）；**①** 导入/词库包读取改走带 128/64MB 上限的 `BackupReading`，过大给中文提示而非 OOM。②（confirmPack 半提交+卡死）、③（skipped 漏计去重）、⑤（空 headword 英文异常外泄）留 1.19.4。
- [门禁](output/fix101/gate-ship105.log)出货趟 **44 套件 / 520 用例（+1 新用例）0 失败**、`w:` 0；变异对照（去唯一性）用例转红、还原全绿。件 [ciyi-1.19.3-dev.apk](dist/ciyi-1.19.3-dev.apk) SHA-256 `55937a42595b8967504d411686424280ef5daef54b5e866fc7c5ae535e267683`；36／1.19.3、无 INTERNET；DB v10/schema9 不变。设备证据 not-run（纯校验/接线、无 UI 变化，JVM+变异把关）。见 [自测报告 §42](docs/自测报告.md#42-1193-导入恢复边界健壮性审计与两处修复2026-11-23round-105)。

## 上一版（1.19.2，历史，不代表 1.20.5 重跑）

- 无障碍审计：静态扫 `IconTap`（10，label 必填自带 semantics）、裸 `clickable`（20，多含文字子节点）、`Icon`（40，在带标签父容器内）、`Image`（0）。结论**覆盖良好**，唯一真缺口＝抽屉词库行重命名/删除图标 Box 无标签。
- 补齐：两个图标 Box 加 `contentDescription = "重命名词库 ${bank.name}"` / `"删除词库 ${bank.name}"`，与 IconTap 风格一致，不改视觉/点击。设备 dump 确认 4 条新 content-desc 进无障碍树；真机 TalkBack 播报记 not-run。
- [门禁](output/fix101/gate-ship104.log)出货趟 **44 套件 / 519 用例 0 失败**、`w:` 0（无新用例，a11y 标签非 JVM 可测）。件 [ciyi-1.19.2-dev.apk](dist/ciyi-1.19.2-dev.apk) SHA-256 `d42757111152e19e11847890ebb8c108431d5f9408ca2a1e0d3f016aef471d9b`；35／1.19.2、无 INTERNET；DB v10/schema9 不变。收场回基线 prefs `8867898e…`/db `4b59e505…`、Downloads 全等。见 [自测报告 §41](docs/自测报告.md#41-1192-无障碍-contentdescription-覆盖审计与补齐2026-11-22round-104)。

## 上一版（1.19.1，历史，不代表 1.20.5 重跑）

- 统计页**挑战徽章**：仅在个人挑战开启时、统计页末尾固定追加一张只读卡（累计 learned/targetWords、进行中/已达成/已结束、窗口与「不影响打卡与连续天数」说明）；未开启时不渲染，零打扰。
- 刻意**不进可自定义模块系统**：给 `StatisticsModule` 加 CHALLENGE 会牵动 `StatisticsPreferencesTest` 里按 MILESTONES 硬编码的 legacy 断言，脆且贵；改为条件 `item{}` 追加，卡片是 `Challenge.Progress` 的纯渲染、无新逻辑。
- [门禁](output/fix101/gate-ship103.log)出货趟 `--rerun-tasks`：**44 套件 / 519 用例 0 失败**、`w:` 0（无新用例）；开发中间趟增量编译绿、模块测试不受影响。件 [ciyi-1.19.1-dev.apk](dist/ciyi-1.19.1-dev.apk) 10,455,414 字节、SHA-256 `74569ff84ad6c7675467b8799cfd37b3ad8a838847f7d229ee1c5c9c5ca88497`；`aapt2` 回读 34／1.19.1、无 `INTERNET`；DB v10/schema9 不变。
- 设备：统计页正常、未开启时挑战卡正确缺席、覆盖安装 33→34 数据不变；**开启态在场记 not-run**（依赖挑战开关设备交互，见 §39）。查看统计使 `study_resume` 被应用写回，逐字节还原回基线。见 [自测报告 §40](docs/自测报告.md#40-1191-统计页挑战徽章2026-11-22round-103)。

## 上一版（1.19.0，历史，不代表 1.20.5 重跑）

- 新增**个人挑战**（opt-in，默认关闭）：抽屉「个人挑战」开关 + 天数/词数两档选择 + 一行实况读数（进行中/已达成/未达成）。定义＝自开启日起 N 天窗口内累计学 M 个不同单词（默认 30 天/300 词；档位 7/14/30/60/90 天、100/300/500/1000/2000 词）。
- **克制边界**：不通知、无排行榜/虚拟币/等级；除挑战达成那一刻的一次性恭喜弹窗（点「知道了」关闭，同一份挑战只说一次）外不弹窗；开启挑战不连带开提醒；起始日与已恭喜标记只在本机不进备份。
- **与现有口径正交**：进度只从每日目标同一份去重 counts 旁路计算，不写 `streak_makeups`、不动 `policySinceDay`、不改 `DailyGoal.progress` 入参 ⇒ 打卡/连续天数/每日目标数字一字不变（设备开启前后抽屉既有文字无丢失）。
- 核心 [Challenge](app/src/main/java/com/ciyi/app/core/Challenge.kt) 纯函数 + 9 个 JVM 用例；变异对照（去窗口上界）转红复绿。设置三键进 prefs/完整备份/自动快照/导入回退，**BackupCodec 与 schema 不变**。
- [门禁](output/fix101/gate-ship.log)出货趟 `--rerun-tasks`：**44 套件 / 519 用例 0 失败**、`w:` 0；开发中间趟增量。件 [ciyi-1.19.0-dev.apk](dist/ciyi-1.19.0-dev.apk) 10,455,414 字节、SHA-256 `994f534b6d2d3204ea11d4c939d44bdf61710bc0ac8b1ac07e5e3744f3652a6f`，`aapt2` 回读 33／1.19.0、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。
- 分层调度取证收尾：去重不成立、算法感知间隔无证据，均不改（见 §39.1）。设备证据：渲染确认；开关切换设备交互因 Compose Switch 不进无障碍树记 not-run；统计页挑战徽章本版未做。证据与未测见 [自测报告 §39](docs/自测报告.md#39-1190-挑战玩法2026-11-22round-102)。收场回基线 prefs `8867898e…`/db `4b59e505…`。

## 上一版（1.18.6，历史，不代表 1.20.5 重跑）

- 分层调度第一切片＝**行为保持的重构＋补测试**：「生词/模糊短期重现」决策抽成 [RepeatPlan](app/src/main/java/com/ciyi/app/core/RepeatPlan.kt) 纯函数，`syncRepeat` 改调用它、行为逐字保留；新增 9 个 JVM 用例。不碰 progress 写回／scope／study_resume／每日上限／配比／FSRS/SM-2 参数／备份／权限。
- 测绘确认「本轮巩固」已有雏形（按张数重现：生词 3/模糊 8，改判熟词撤未刷到的重现卡）；缺口是 FSRS 复用 SM-2 张数、重现卡与到期卡可能双份、零测试。本切片补测试＋抽函数；**算法感知间隔与去重留待下一切片**（前者带推荐给用户定）。
- [门禁](output/fix101/gate-tests.log)：**43 套件 / 510 用例（501+9）0 失败**、`w:` 0；[变异对照](output/fix101/mutation-clamp.log)（去掉 insertIndex clamp）转红、还原复绿。包 [ciyi-1.18.6-dev.apk](dist/ciyi-1.18.6-dev.apk) 10,455,414 字节、SHA-256 `dc1beda783f09617104841eb6ded567124ce6cb7ff047e4291ad0a6574a4f7a8`，`aapt2` 回读 32／1.18.6、无 `INTERNET`。
- 无 UI／语义变化，设备回归记 not-needed（JVM 把关）；仅验覆盖安装 31→32 数据逐字节不变，设备留在 1.18.6。证据见 [自测报告 §38](docs/自测报告.md#38-1186-分层调度第一切片重现决策抽纯函数补测试2026-11-21round-100101)。

## 上一版（1.18.5，历史，不代表 1.20.5 重跑）

- 对话框家族横屏收尾：`TemplateDialog`、`PersonalContentConflictDialog` 加入横屏加宽（容器 880→1540 px）；后者标题由主题默认 24.sp 统一到 17.sp Medium。至此**七个对话框正文全部有滚动护栏、六处横屏加宽**，大字号/横屏下决策与帮助文本不再被永久裁掉。
- TemplateDialog 2.08× 横屏实测视口 **268→440 px**、读全滚动 **17→14 帧**；1.0× 竖屏分支不变。PersonalContentConflictDialog 冲突路径已用自建冲突夹具补测（标题单行、列表可滚、只预览不合并）。
- [门禁](output/fix99/gate-tests.log)两腿：`--rerun-tasks` 26 任务全执行、**42 套件 / 501 用例 0 失败**；[`build-apk.sh`](output/fix99/gate-apk.log) 腿 `w:` 0。包 [ciyi-1.18.5-dev.apk](dist/ciyi-1.18.5-dev.apk) 10,455,414 字节、SHA-256 `0ed39809cdb6565bbb0e48596e5b78b9f0de96c75220e67cf35cb165a6fe23ea`，`aapt2` 回读 31／1.18.5、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。
- 设备证据：[自测报告 §37](docs/自测报告.md#37-1185-对话框家族横屏收尾2026-11-21round-99)。收场 [final99.json](output/fix99/final99.json) 回基线：db `4b59e505…` / prefs `8867898e…`、16 表 27,626 行、events 304/review 173、Downloads 全等、夹具已删。
- 未测：PackDialog 多包溢出、RenameDialog 键盘弹起、真机／浅色／其他字号／TalkBack、真正执行替换或导入后的排版；PersonalContentConflictDialog 在 l208 列表视口仅 181 px（可滚但偏挤）。对话框可读性线至此收尾，下一步转功能线（分层调度／挑战）。

## 上一版（1.18.4，历史，不代表 1.20.5 重跑）

- 决策对话框正文可滚动：替换全部确认、导入词本、导入词库包、重命名词本四个对话框的正文加 `heightIn(max = 430.dp)` + `verticalScroll`；前三个另加横屏加宽（容器 880→1540 px）。此前它们是**裸容器**——无上限也无滚动，内容一超高就被永久裁掉。
- 修掉两个像素级实证的缺陷：① 替换全部确认在 2.08× 横屏 7 行告知只剩 4 行、下留白 0、无滚动，缺的正是「修订与笔记将被清空。恢复前会保存本地快照。」；修复后末带由满宽 734 px 的 mid-line 变 245 px 句尾，整句静止态可读。② 导入词本预览在 2.08× 把样本英文词挤到 **0 宽**（`Row` 先量无 weight 的释义吃满整行），行高撑到上千 px，命名输入框与页脚被顶出裁剪区（中段约 1000 px 空白）；改上下堆叠后两词各 361／347 px，输入框与页脚竖屏静止态可见、横屏滚到底可见。
- 回归带对照：1.0× 竖屏与 2.08× 竖屏确认框读数与 1.18.3 逐字相同；1.0× 横屏加宽后 3 行→2 行放全（有意改善，不宣称逐字节不变）；导入预览 1.0× 不变。TemplateDialog 作为「有护栏」对照在 l208 滚 17 帧到底。每档 `DURABLE 15`，只取消不确认不导入。
- [门禁](output/fix97/gate-tests.log)两腿分取：`--rerun-tasks` 测试腿 26 任务全执行、**42 套件 / 501 用例 0 失败**；[`build-apk.sh`](output/fix97/gate-apk.log) 腿 76 任务、测试 UP-TO-DATE 不作用例读数；两腿 `w:`／`e:` 均 **0**。包 [ciyi-1.18.4-dev.apk](dist/ciyi-1.18.4-dev.apk) 10,455,414 字节、SHA-256 `664e6747b7e9bc9fce3b2d3e7c49167aa0b2e1661b20a8bdc81bcc4026739e8f`，`aapt2` 回读 30／1.18.4、无 `INTERNET`；DB 仍 v10、备份仍 schema 9。改动范围扫描只命中 `AppRoot.kt` 与 `build.gradle.kts`；「裸正文归零」断言在 1.18.3 上会报 4，能失败。
- 设备证据与测绘账本：[自测报告 §36](docs/自测报告.md#36-1184-决策对话框正文可滚动与横屏加宽2026-11-21round-9698)（36.1 七对话框护栏账本、36.2 两缺陷像素证据、36.3 改法锚点、36.4 门禁、36.5 七条仪器教训、36.6 回归差值、36.7 还原、36.8 未测）。收场 [final98.json](output/fix98/final98.json) 回到本轮开工前基线：db `4b59e505…` / prefs `8867898e…`、16 表 27,626 行、`learning_events 304`／`review_log 173`、Downloads 全等、夹具已删。
- 已知代价与未测：三个决策对话框 1.0× 横屏也变宽、导入样本改上下堆叠（1.0× 竖屏行布局随之变）；`PersonalContentConflictDialog`（需冲突夹具）、`PackDialog` 多包溢出、`RenameDialog` 键盘弹起、真机／浅色／其他字号／TalkBack、真正执行替换或导入后的排版均未测。TemplateDialog 横屏视口仍仅 268 px（有护栏可滚但挤），记范围外。功能边界见 [使用与构建说明 §4.32](docs/使用与构建说明.md)。

## 上一版（1.18.3，历史，不代表 1.20.5 重跑）

- 「从备份恢复」预览不再「横屏只剩一行、按钮折字」：横屏走 `DialogProperties(usePlatformDefaultWidth = false)` 并自行居中，对话框容器 880→**1540 px**（M3 的 560dp 上限绑定），正文宽 748→**1408 px**；确认键 `Row`→`FlowRow`，宽度不够时整颗按钮换行而不是把标签折字。正文 `heightIn(max = 430.dp)` 上限**一字未动**——上一轮已证它在横屏根本不绑定，抬它无用。
- 专用模拟器实测（density 440，四档 1.0×／2.08× × 竖屏／横屏）：**2.08× 横屏正文视口 132→440 px**，高度收支逐项对得上（按钮两排 309 px→一排 116 px 让出 193 px，旧布局空着的窗口余量再让出 115 px，132+193+115=440）；末句「2 条个人内容 · 0 个合并冲突」的墨宽 **130→836 px**、墨点 2367→11334，四边留白 32/25/3/3 全正，到底帧数 14→9、末句首现由第 10 帧提前到第 4 帧。**2.08× 竖屏「合并导入」盒高 231→116 px**、双档墨带 2 行→1 行，正文视口仍 1183 px（上限依旧绑定，没变矮）。
- 非回归判据带能失败的对照：**1.0× 竖屏几何逐字节相同**（窗口盒不变、27 节点数不变），文字归一活计时后也全等，唯一原始差异是界面上活着的「未提交计时 38 分→37 分」；**1.0× 横屏确实变宽**但正文视口高 557 px 不变、三颗按钮盒高仍 55 且各一行、末句仍单行完整——属改善，不宣称逐字节不变。同一几何判据比 1.18.2 的 p100 与 l100 判 false，证明断言不是恒真。
- [门禁](output/fix94/gate-tests.log)两腿分取：`:app:testDebugUnitTest --rerun-tasks`（26 任务全执行）聚合 **42 套件 / 501 用例，失败 / 错误 / 跳过 0**；[`bash build-apk.sh`](output/fix94/gate-apk.log) 那腿测试是 `UP-TO-DATE`，**不作用例读数**；两腿 `^w:` 与 `^e:` 均 **0**。包 [ciyi-1.18.3-dev.apk](dist/ciyi-1.18.3-dev.apk) **10,455,414 字节**，SHA-256 `8aa61f0bdb1ab9994dc2076eee4ca87bf668fbe879c3bed9fdc92cef32afcc93`（字节数与 1.18.2 相同纯属巧合，身份只认哈希），`aapt2` 回读 `versionCode 29` / `versionName 1.18.3`，release / 交付 / 已安装三份同字节；权限仍只有开机自启、动态接收器与通知三条、无 `INTERNET`，DB 仍 v10、备份仍 schema 9、设置键数不变。改动范围经机械扫描只命中 `AppRoot.kt` 与 `app/build.gradle.kts`（[scope94.json](output/fix94/scope94.json)，epoch 阈值对照报 132）。
- 设计依据不是猜：拆 material3 1.4.0 与 ui 1.12.1 的字节码读到 `DialogMinWidth 280.dp / DialogMaxWidth 560.dp`、按钮槽是 `AlertDialogFlowRow`、正文槽是 `weight(1f, fill = false)`、外层 Box 用 `TopStart`（所以必须自己居中）、`DialogLayout` 在 `usePlatformDefaultWidth=false` 时把窗口宽设为 `MATCH_PARENT`。这解释了上一轮「四档窗口宽都是 880 px、横屏白空 1460 px」的成因（[自测报告 §35.7](docs/自测报告.md#357-机制依据读-m3-140-字节码不靠猜)）。
- 设备证据：[自测报告 §35](docs/自测报告.md#35-1183-恢复预览横屏与大字号按钮落地2026-11-21round-9495) 记四档差值总表、末句墨宽见证、按钮墨带双档读数、几何非回归对照、六条仪器与口径教训。四档各自 `DURABLE 15`，预览后一律点「取消」、`settledHasDialog` 全 false，**未执行任何合并或替换**；收场 [final95.json](output/fix95/final95.json) DB `4b59e505…` / prefs `8867898e…`、16 表 **27,626 行**、显示档回基线、Downloads 清单全等、本轮夹具已删，覆盖安装 28→29 前后 db/prefs 逐字节不变。
- 已知代价与未测：1.0× 横屏对话框变宽后正文单行字数变多；2.08× 竖屏按钮改两排堆叠（三颗标签净宽约 979 px > 正文 748 px，一排放不下）。真机与其他分辨率／密度、浅色主题、1.0×／2.08× 之外的字号、横屏键盘弹起态、`PersonalContentConflictDialog` 与「替换全部」确认子对话框（本轮未改）、真正执行合并／替换后的排版、TalkBack 均未测。功能边界见 [使用与构建说明 §4.31](docs/使用与构建说明.md)。

## 上一版（1.18.2，历史，不代表 1.20.5 重跑）

- 横屏刷词不再「看不见单词」：头部把 tabs 与「词库名 · 今日达标」并成一行，背面评分行移出滚动列并整行铺开，正面词头走双栏不再被裁。专用模拟器实测卡面可用高度 1.0× 512→**647 px**、2.08× 296→**575 px**；2.08× 横屏正面词头从「无障碍层级里根本没有」变成自然 201 px 完整，背面三颗评分标签首次同框（此前 1.0× 只剩 19 px 一条、2.08× 任何滚动位置都凑不齐三颗）。
- 主链路实测可用：横屏点评分标签一次即暂存、再点取消，含旧裁线以下 `(940,884)` 那一点（1.18.1 是死区）；药丸之外的 `(940,930)` 作为对照什么都不触发。四条腿全程 `learning_events` 304→304、`review_log` 173→173，暂存不写学习数据。
- 只改 UI 分层：竖屏两分支的渲染未变——这句已从源码级判语升为设备实测判语：1.18.1 `36f42159…` 与 1.18.2 出货件在 1.0×／2.08× × 正面／背面四帧的 `com.ciyi.app` 节点树**逐字节相同**、首个应用文字以下像素差异 **0**（差异全在状态栏时钟带内且不超过同件重装的地板），另配横屏阳性对照与「重装自我对照」两条能失败的判据，见 [自测报告 §33.12](docs/自测报告.md#3312-竖屏-ab-实测1181-与-1182-的节点树与像素2026-11-20round-90)。评分／排期／撤销／备份逻辑零改动。内容没超出盒子就不挂滚动这条硬要求已兑现（uiautomator 可滚动容器数：正面两档与 1.0× 背面各 0 个、2.08× 背面 2 个），栏内拖拽只滚动不提交，拖回后与静止态逐字节相同。
- [门禁](output/landscape85/gate-1.18.2b.log)：`build-apk.sh` 里 `compileDebugKotlin`／`compileReleaseKotlin`／`testDebugUnitTest` 均为执行行，**Kotlin 警告 0 条**；`:app:testDebugUnitTest --rerun-tasks` 下 42 套件 / 501 用例，失败 / 错误 / 跳过 0（早先 UP-TO-DATE 的 XML 不作出货件读数）。包 [ciyi-1.18.2-dev.apk](dist/ciyi-1.18.2-dev.apk) 10,455,414 字节，SHA-256 `666c8ba63c3f74c6ad8514f320160c13b7f46398308db88c5d5f66c166585f11`，release / 交付 / 已安装三份同字节；权限集合仍只有开机自启、动态接收器与通知三条、无 `INTERNET`（并按 [`aapt2 dump xmltree`](output/landscape86/perms-1.18.2.log) 逐字节复核），DB 仍 v10、备份仍 schema 9、设置键数不变。
- 两件字节之间做过桥接复验：首验件 `1e2959bf…` 有 2 条恒真条件警告，清零后重建成 `666c8ba6…`，同一批设备腿在两件上重跑，四档八屏的无障碍节点树**逐字节相同**（含两条能失败的对照），点按／滚动揭示／提交／墨迹读数一致。
- 设备证据：[自测报告 §33](docs/自测报告.md#33-1182-横屏落地头部压成一行与评分行钉出滚动列2026-11-20) 记四档显示矩阵、词头墨带见证（末行墨 854，裁线 882 之上还剩 28 px，含四条对照）、四腿点按、2.08× 背面滚动揭示、九组手势归属腿，以及两条负结果（「520 px 不提交」被三次重复推翻，据此的修复已回滚并重建成同字节件；`verticalArrangement` 在溢出滚动列里是死参数，改前改后节点树逐字节相同）。覆盖升级链六跳前后 DB／prefs 逐字节不变，测试现场已还原，独立核验 `FINAL_OK`（[final86-end.log](output/landscape86/final86-end.log)）。
- 已知代价与未测：1.0× 横屏正面词头改走 compact（0.62 系数）后字号变小（424×154 → 257×96）；2.08× 横屏背面内容带仍只有 298 px，词头加音标要拖一次才看全；≥12 字母的长词、500–600 px 贴线上滑、真机与其他分辨率／密度、浅色主题、TalkBack、1.0×／2.08× 之外的字号档、横屏拼写页与旋转瞬间的草稿保留均未测。功能边界见 [使用与构建说明 §4.30](docs/使用与构建说明.md)。

## 上一版（1.18.1，历史，不代表 1.20.5 重跑）

- 损坏或截断的 gzip 备份现在提示「压缩备份已损坏或不完整，请重新选择或导出备份」。仅转换 gzip 格式或提前结束异常，保留原 cause；真实 I/O 故障及大小限制不被改写，不修复文件、不绕过校验、不自动恢复。
- [构建](output/gzip82/build.log) exit 0，76 个实际任务全部执行，42 套件 / 501 用例通过；新读取器 13 例全绿，旧实现有 5 例真实失败。最终包 SHA-256 `36f4215963dd6195848b9974069a10a91c5a647f69bf6ace22cf00e20dedf857`，release / 交付 / 安装字节一致；新中文整句实际存在于 DEX，旧包与不存在串对照为 0。
- 正常 JSON/gzip 的预览取消及六种错误输入均有本轮实际截图；[最终独立核验](output/gzip82/verify-final.json) 160/160 通过，18 个失败对照与 1 个行重排阳性对照通过。覆盖升级保留 DB/prefs 字节与 16 表；运行后耐久数据与两份草稿保留，测试现场已逐字节还原，仅清本轮自有夹具。
- 同一句提示另在 1.0×／2.08× 字号 × 竖屏／横屏 四档下补验：八个拒收流程的 64 张连拍里逐字转录并量得墨迹带完整（2.08× 竖屏折两行、2.08× 横屏单行），恢复预览末行以像素判据证明未被裁剪；本轮不改任何源码与安装包。12 流程 124 张稳态取景经独立核验 [verify-final.json](output/display83/verify-final.json) **303/303、exit 0**，自测 109/109（98 负控 + 10 阳性对照 + 1 CLI 检查）。过程、作废归档与未运行项见 [自测报告 §31](docs/自测报告.md#31-1181-中文提示的大字号与横屏补验2026-11-19)。
- DB、备份 schema、设置、调度、提醒与权限不变，无 `INTERNET`。设备范围为专用模拟器深色主题；该提示已覆盖默认与 2.08× 字号、竖屏与横屏，浅色主题、真机、完整合并 / 替换、大文件压力或全部旧功能 UI 回归仍未跑。功能边界见 [使用与构建说明 §4.29](docs/使用与构建说明.md)，证据和未运行项见 [自测报告 §30](docs/自测报告.md#30-1181-损坏-gzip-中文提示与回归2026-11-19)。

## 更早（1.18.0，历史，不代表 1.20.5 重跑）

- 抽屉「学习工具 → 自主小测」进入；搜索全部词库或已有卡片夹，每次最多 80 条候选，选入 1–20 词。先看英文回忆，再点「看释义」自评；结果不是正确率，不代表掌握度。
- 「再练待巩固」只重练还需练习 / 跳过的词；「重新选词」保留原选择。旋转或进程仍在的退后台不丢状态，确认离开或进程结束清空，不持久化小测。
- 个人释义优先，显式空白不能加入，null 回退词库。题目 / 结果保存同一原文快照，展示沿用强边界只读分行；不改原文、学习记录、复习排期、每日目标、里程碑或提醒。DB 仍 v10、备份仍 schema 9、权限不变，无 `INTERNET`。
- 最终包 SHA-256 `6080b96cc4e91538b8c82d74f53a412464b992e581713bc91db58e3e32f1b83e`；[最终构建](output/quiz79/build-release.log) exit 0，42 套件 / 494 用例通过；模型变异 9 / 4 例失败，真实旧控制器 1 例失败。release / 交付 / 安装包同字节，覆盖升级 16 表不变；设备范围及未运行项见 [自测报告 §27](docs/自测报告.md)，使用边界见 [使用与构建说明 §4.28](docs/使用与构建说明.md)。
- [独立核验](output/quiz79/verification.json) 91/91、exit 0；自检故意错误，56 项转红、exit 1。刷卡 / 拼写原页计时阳性增长，小测内约 32 / 33 秒均停止累计；恢复前 15 张耐久表和 prefs 未变，数据库 / prefs 已逐字节恢复，16 表、字号与旋转设置回到基线。
- 后续补验未改产品或 APK：[独立核验](output/regression80/verify-final.json) 135/135、12 个失败对照被捕获。确认退出小测后刷卡 / 拼写原草稿保留且计时恢复；真实导出备份的 11 表、31 项设置及校验和一致，恢复预览取消不清会话。恢复前核验耐久数据未改，结束已逐字节还原测试现场；未执行完整合并 / 替换恢复，细节与未运行项见 [自测报告 §28](docs/自测报告.md#28-1180-小测退出恢复与备份只读补验2026-11-19)。

- 坏备份补验仍沿用原 APK：[独立核验](output/backup81/verify-final.json) 137/137，14 个失败对照与 1 个行重排阳性对照通过。正常 JSON/gzip 均可预览取消，非法 JSON、缺校验和、篡改、更高版本和损坏 gzip 均有实际错误截图；15 张耐久表与两份草稿保留，测试现场已还原。该历史包的损坏 gzip 显示英文底层异常，后续已由 1.18.1 修复并重新取证（§30），不改写本条旧版观察；未执行完整恢复或大文件压力，详见 [自测报告 §29](docs/自测报告.md#29-1180-坏备份拒收与-gzip-预览补验2026-11-19)。

## 上一轮（1.17.7，历史，不代表 1.18.0 重跑）

- 释义仅在刷词卡片背面与完整词条详情中做显示分行：内嵌的独立词性标记或原有顺序编号可起新行，不自动添加编号或项目符号，不做语义提取，也不保证一行就是一个独立义项。
- 分号不是分行依据；只插入换行，原始字符、空白、编号与既有行尾保留。括号 / 引用内的标记、小数和版本号受到保护，无法确定的结构保守保留。
- 个人修订优先，`null` 回退词库原文，显式空字符串隐藏释义；原文查看、编辑器、搜索、拼写、导入导出与备份不套用分行格式。DB 仍 v10、备份仍 schema 9，不改设置、调度、提醒或挑战玩法。
- 最终构建 [output/build78-final.log](output/build78-final.log) exit 0；测试 XML 为 40 套件 / 454 用例，失败 / 错误 / 跳过均 0，其中新增 `MeaningLayoutTest` 25 例。[output/mutation78/](output/mutation78/) 中 baseline 25 例全绿、noop 19 例失败、semicolon 20 例失败。
- 最终 APK 已安装且安装字节与交付件相同；新包含 `MeaningLayout` 描述符，1.17.6 对照包不含，权限集合不变且无 `INTERNET`。功能边界见 [使用与构建说明 §4.27](docs/使用与构建说明.md)，本轮证据见 [自测报告 §26](docs/自测报告.md)，不据此宣称全设备验收或所有功能无回归；另由 [output/verify-device78.cjs](output/verify-device78.cjs) 实读核验取证后数据库 / 偏好逐字节恢复及字号回到 1.0，48/48 项通过，故意错误的自检档 7 项失败。

## 上一轮（1.17.6，历史，不代表 1.17.7 重跑）

- 「从备份恢复」的预览对话框在合并 / 替换全部之前多显示一行现读实况：`本机有 N 个未完成会话（刷卡 X 张 · S 张已暂存评分 · 拼写 W 词 · P 个正在输入 · 未提交计时 M 分）。恢复后这些进度会放弃，从队首重新开始。` 数字来自点下备份文件那一刻现读 SQLite 的易失会话表 `study_resume`（[ResumeSummary.kt](app/src/main/java/com/ciyi/app/data/ResumeSummary.kt) 聚合，[AppRoot.kt:683](app/src/main/java/com/ciyi/app/ui/AppRoot.kt#L683) 显示），不是缓存也不是写死的样例；会话数为 0 时整行不出现。
- 为什么加：备份会清掉正在进行的会话这条边界一直只写在文档 §9 的散文里（[使用与构建说明 §4.26](docs/使用与构建说明.md)），而它正好是「按了才后悔」的那类损失——用户看不到自己会放弃什么。本轮只做只读告知，不改恢复行为本身：确认后这些进度仍然会被放弃。
- 口径与损失范围对齐：已暂存评分只算草稿档位非「未评分」的卡片；计时只累加**尚未落库**的前台时长（已提交进 `review_log` 的时长不在其中）；解不开的行与空队列行按「没有可放弃的东西」跳过，不报错也不计入会话数；满 1 分钟才显示分钟分项。
- 新增 7 条 JVM 用例（39 套件 / 429 用例，此前 38 / 422）+ 两条变异对照（暂存计数恒 0 → 2 条失败；去掉「空队列算没有」→ 1 条失败）。门禁 76 个任务全部执行，`BUILD SUCCESSFUL in 2m 34s`；变异还原后复跑产出同一字节（[output/gate-1.17.6c.log](output/gate-1.17.6c.log)）。
- 设备侧四趟取证 + 独立重算逐字比对：核验 [output/verify-device77.cjs](output/verify-device77.cjs) → [device77-verification.log](output/device77-verification.log) **40/40、exit 0**，`--self-test` 8 项转红。排版复量：1.0× 首屏可见、行盒 748x150、余量 11 / 8 / 1 / 3px；2.08× 需下滑 2 次才整行进入正文可见区（行盒 748x618、离裁剪边 264px、余量 23 / 17 / 3 / 3px）。过程与坑见 [自测报告 §25](docs/自测报告.md)。
- 未验收：2.08× 下要靠下滑才看到这行的可发现性没做用户测试；「确认恢复之后确实放弃」本轮没重跑（1.14 实测覆盖）；浅色主题、≥3.0× 极端缩放、横屏、真机、TalkBack 播报。本轮未改：挑战玩法、分层调度、义项模型、草稿只读导出。

## 更早（1.17.5，不代表 1.17.6 重跑）

- 抽屉「调度算法」副标题原句「FSRS-5 **更贴合记忆曲线** · 随时切换，不重置进度」的前半句是一条没有实测支撑的效果断言——本应用从未做过任何记忆保持率对比。现改为「FSRS-5 与 SM-2 两种算法 · 随时切换，不重置进度」（[CiyiDrawer.kt:1118](app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt#L1118)），只陈述已验为真的三件事：有两套、能切换、不动进度。文档 FAQ 里的散文版同步改掉，并补上「两者谁记得更牢，本应用没有实测数据，不作比较」（[使用与构建说明 §9](docs/使用与构建说明.md#9-备份与恢复)）。SM-2 保留可切换，不做下线或隐藏。
- 产品侧改动量：一句 UI 字符串 + 一句文档 + 版本号，零行为改动、零数据迁移，因此不新增 JVM 用例。门禁 [output/build-1.17.5.log](output/build-1.17.5.log)：`BUILD SUCCESSFUL in 1m 40s`，38 套件 / 422 用例、失败 / 错误 / 跳过均 0，最新测试 XML 时间戳晚于源码改动、交付副本晚于 XML。DB 仍 v10、备份仍 schema 9、无新增权限、无 `INTERNET`。
- 文案变长引入的排版风险按大字号同一口径量了：新串 1.0× 行宽 594 → 617px（+23px，盒高与下缘余量 66px / 19px 未动）；2.08× 折成两行 66 → 276px（比值 4.18），墨迹 698x195、下缘余量 37px，标题 + 副标题 + 两个 chip 四节点齐全且都在自己盒内（余量 12~46px）。核验 [output/verify-device76.cjs](output/verify-device76.cjs) → [device76-verification.log](output/device76-verification.log) **38/38、exit 0**。
- 四条反向对照：`CONTROL-KNOWN-OLD` 在 1.17.4 旧帧判出「旧串在、新串缺席」；`COUNTER-CONTROL` 让归零用的同一计数器在旧帧读到 1，证明那个「0」是量出来的；`APK-STRING` 直接拆开交付 APK 数 dex 里的串（新串片段 1 次、旧串片段 0 次、一条从没存在过的对照串 0 次），因为最终那趟构建里 `compileReleaseKotlin` 是 `UP-TO-DATE`，产物身份不能只靠构建日志说话；`--self-test` 把期望串反过来、把余量门限与缩放比值抬到实测之上、把 APK 内新串期望改成 0，16 项转红、exit 0（[device76-selftest.log](output/device76-selftest.log)）。
- 去掉「更贴合记忆曲线」后选中态仍可辨：两档下恰好一个 chip 的字色是 sage 强调色（`147,177,154`，G−B=23），另一个是中性软墨（`195,190,178`，G−B=12），带强调色的正是「SM-2」，与三份 prefs 快照及现装的 `algo_mode=SM2` 对上。取证全程没点过 chip，所以这条同时是「本轮没动调度」的证据。
- 截图对照：[改口前 100% 那一行](docs/shots/v1175/before-100-algo-row.png) / [改口后 100%](docs/shots/v1175/after-100-algo-row.png) / [改口后 208%（副标题折两行）](docs/shots/v1175/after-208-algo-row.png)。未验收：点击 FSRS chip 后的选中态转移（本轮只读不点）、浅色主题下的字色判据、≥3.0× 极端缩放、横屏、真机、TalkBack 播报。

## 更早（1.17.4，不代表 1.17.6 重跑）

- 统计页「自定义 → 布局」每行的上下移按钮在 2.08× 系统字号下被削掉箭头尖：按钮是 `IconButton`（内容硬定 48.dp）里放 22.sp 的「↑」「↓」文字，字号会长高、盒子不会。缺陷帧实测箭头文本盒 63x132（正好等于按钮高）、墨迹 29x69 且下缘余量 0px；同一支在 1.0× 是 14x36，按字号应放大约 75px。
- 现在按钮自己摆一个可生长的盒：`sizeIn(minWidth = 48.dp, minHeight = 48.dp)` + `clip(CircleShape)` + `clickable`，48dp 只做触摸下限。修复后 2.08× 文本盒 63x171、按钮盒 132x171、墨迹 29x75、下缘余量 33px；1.0× 逐项与修复前相同（30x83 / 132x132 / 14x36，1.0× 前后裁切图 SHA-256 相同）。
- 第一版只把调用方的 `size(48.dp)` 换成 `sizeIn(min…)`，被设备读数当场否掉——`IconButton` 内部还会再串一次自己的 `size(48.dp)`，外层下限拦不住内层硬定高。那一版字节未对外交付，过程与教训见 [自测报告 §22.3](docs/自测报告.md#223-第一版修法是死的本轮最该留的一条)。
- 这一处是补扫出来的：[output/scan74.cjs](output/scan74.cjs) 把容器层从 `Box` / `Column` / `Row` 扩到任何 PascalCase 可组合调用，当前字节读数 `固定 dp 尺寸 193 行 → 任何可组合调用紧邻 66 → 块内有文字 29`，29 处里新增真缺陷只有这一处，其余按源码定性。
- 本轮只改一个按钮的容器写法与版本号，不改文案、状态逻辑、数据路径，因此不新增 JVM 用例、不做变异对照。门禁 `./build-apk.sh -q` exit 0，38 套件 / 422 用例、失败 / 错误 / 跳过均 0（最新测试 XML 时间戳晚于源码改动、交付副本晚于 XML）。DB 仍 v10、备份仍 schema 9、设置键数不变、无新增权限、无 `INTERNET`；核验 [output/verify-device74.cjs](output/verify-device74.cjs) 为 29/29 通过、`--self-test` 那趟 5 项转红 exit 1；截图在 [docs/shots/v1174/](docs/shots/v1174)。未验收：按钮命中区新增的 39px 高度能否点着（只做了几何推断）、TalkBack 播报、真机、3.0× 以上极端缩放、横屏。

## 更早（1.17.3，不代表 1.17.6 重跑）

- 刷词页底部提示在 2.08× 被 18dp 定高盒压成一条切片（墨迹只剩 9px 高的一条横带）：`FeedScreen.kt:476` 改为 `heightIn(min = 18.dp)` 并给这段文字显式行距 + 关掉系统字体留白，文本盒 408x50 → 408x94、墨迹高 9 → 62px；1.0× 墨迹 190x30 与修复前逐像素相同。
- 学习记录改判面板的两个动作 chip 原本挤在一个 `Row` 里，2.08× 下第二个被压到 106px、屏幕只剩「现」一个字：`ExtrasScreens.kt:1716` / `:1733` 换成 `FlowRow`，第二个 chip 文本盒 106 → 408px、墨迹宽 398px；1.0× 仍两个同行且宽度 231 / 198 不变。下面那排档位 chip 是同一处写法，一并换掉（实测 2.08× 三个档位盒 136x121 与 1.17.2 相同，本来没裁，改它是为了不再依赖「同行还剩多少宽度」）。
- 同类站点的机械扫描与逐站点账本见 [自测报告 §21.3](docs/自测报告.md#213-站点账本)：11 处候选逐处定性，横向再补扫非 `Spacer` 的精确 `.width(N.dp)` 6 处，真正夹住文字的三处（`DetailLine` 74.dp、`LogLine` 90.dp、`CheckDay` 56.dp）都是折行而非裁切。§21.3 第 9 行当时把上下移按钮误记成「无文字可裁」，已由 1.17.4 修正并补了扫描口径。
- 门禁 [output/gate-1.17.3.log](output/gate-1.17.3.log)：`BUILD SUCCESSFUL in 3m 52s`、38 套件 / 422 用例全绿；核验 [output/verify-device71.cjs](output/verify-device71.cjs) 为 29/29 通过（`--self-test` 翻转 13 项、exit 1）。交付副本 `dist/ciyi-1.17.3-dev.apk` 10,406,262 字节、SHA-256 `3152b31e…`，截图在 [docs/shots/v1173/](docs/shots/v1173)。详见 [自测报告 §21](docs/自测报告.md#21-1173-大字号同类缺陷体检固定尺寸容器账本2026-11-18)。

## 更早（1.17.2，不代表 1.17.6 重跑）

- 统计页「今日」指标格的列数不再看字号档位，而是量最宽标题 / 单位行的实测像素宽：放得下半格内容宽就两列，放不下才单列。原来的 `fontScale <= 1.3f` 判定把系统字号预设上限当成了上限，用户手调的 1.31× / 1.5× 因此白白塌成一列（914px 格子里只放 177px 标签）。实测 1.0× / 1.31× / 1.5× 两列且第二列左缘同为 590px，2.08× 按规则退回单列。
- 刷词卡片「复习」徽标显式 `lineHeight = 12.sp` 并关掉系统字体留白：2.08× 的边框盒从 166x154 的近正方形收到 166x98，1.0× 从 103x82 收到 103x55，墨迹宽 53 / 113px 不变、四边都在盒内。
- 被否掉的中间修法留作反例：把规格抽成顶层 `TextStyle` 常量再走 `style =` 传参会丢掉基础样式行高，1.0× 标题盒 66px → 40px，属于默认字号位移；已回退为 `Text(fontSize =, letterSpacing =)` 参数形式，并用 `AFTER-NO-DRIFT-100` / `REVERT-PROBE-DRIFT-FOUND` 两条断言钉住。
- 圈选四处里的第二处（抽屉 200% 的字形图标列）已由 1.17.1 修好，本轮没改 `CiyiDrawer.kt`，仍在同一份 1.17.2 字节上复测未回归：「拼」字形墨迹 1.0× 为 28x29、2.0× 为 55x56，同比 1.93 倍并越过修复前固定 `20.dp`（本 AVD 55px）的上限，断言 `AFTER-DRAWER-GLYPH-FREE` 锁住这组读数。
- 本轮只改布局判定与一处文字行距，不改文案、状态逻辑、数据路径，因此不新增 JVM 用例、不做变异对照。门禁 [output/gate-1.17.2.log](output/gate-1.17.2.log)：`BUILD SUCCESSFUL`、38 套件 / 422 用例全绿、无 Kotlin 警告；核验 [output/verify-device70.cjs](output/verify-device70.cjs) 为 32/32 通过（`--self-test` 那趟翻转 20 项期望、exit 1）。DB 仍 v10、备份仍 schema 9、权限集合不变、无 `INTERNET`，截图在 [docs/shots/v1172/](docs/shots/v1172)。详见 [自测报告 §20](docs/自测报告.md#20-1172-非标字号下统计页与卡片徽标排版复核2026-11-17)。

## 更早（1.17.1，不代表 1.17.2 重跑）

- 抽屉里的字形图标（`↶` `×` `↑` `⇄` `↺` `表` `包` `录` `拼`）在 1.5× 及以上系统字号下曾被一个固定 `20.dp` 方框夹住裁成残片：图标本身按 sp 定字号会随系统字号长高，方框不会。现在方框只锁宽度，宽度按 `20.dp × fontScale`（下限 1.0）同比放大，高度交回文字。
- 实测口径：修复前 1.5× / 2.0× 的 `↶` 节点都是 55x55（同行标题已 102 / 121px 高），修复后 63x95 / 77x116；1.0× 是对照腿，图标墨迹宽 44px、图标左缘 x=73、标题左缘 155px 全部与修复前一致，默认字号排版没有被动过。矢量图标行（`Icons.*`）本来就不被裁剪，本轮未改。
- 同时补齐 1.17.0 遗留的大字号验收：1.0× / 1.5× / 2.0× 三档都跑了逃生口两行，失败副标题与放弃副标题逐字完整、多行折行（1.5× 各 2 行、2.0× 各 4 行），未出现省略号。
- 本轮只改一个容器尺寸与版本号，不改文案、状态逻辑、数据路径，因此不新增 JVM 用例、不做变异对照。门禁 [output/gate-1.17.1.log](output/gate-1.17.1.log)：`BUILD SUCCESSFUL in 3m 26s`、76 个任务全部执行、38 套件 / 422 用例全绿、无 Kotlin 警告；核验 [output/verify-device69.cjs](output/verify-device69.cjs) 为 27/27 通过（`--self-test` 那趟翻转 4 项期望得 23/27、exit 1）。DB 仍 v10、备份仍 schema 9、权限集合不变、无 `INTERNET`，截图在 [docs/shots/v1171/](docs/shots/v1171)。详见 [自测报告 §19](docs/自测报告.md#19-1171-抽屉字形图标的大字号裁剪修复2026-11-17)。

## 1.16 新增（历史）

- 学习统计新增可选第六模块「学习里程碑」（`MILESTONES`），**默认隐藏**；旧五模块设置升级后也不会自动显示。到「学习统计 → 自定义 → 布局」启用、排序并保存；取消不应用草稿，恢复默认仍只显示原五模块。
- 100 / 500 / 1000 词三档表示**累计学习过的不同单词**，不是客观掌握量。识词与专项刷卡练习跨全部日期、词库去重，不受当前词库、核心词筛选或现有 / 已删除词库归属限制；拼写、系统事件、未来记录与撤销事件不计入。未被任何事件关联的旧 `review_log` 计入；已关联撤销事件的评分日志不能作为旧记录回退计数。
- 里程碑由保留的学习历史即时推导，不持久化成就或解锁状态。撤销某词唯一有效学习记录会使累计数与达成状态回退；单词重置保留历史；整库重置会删除相关学习历史，累计数可能回退。无新通知、无新权限，不改变排期或既有提醒开关。
- DB 仍 v10、备份仍 schema 9；布局继续位于 `settings.statistics.order` / `hidden`，完整备份仍 31 个设置键、自动快照仍 20 个，不另存里程碑成绩。
- 1.5 倍系统字号实测发现共享 `ScreenHeader` 副标题被裁切，已将 `ExtrasScreens.kt:1796` 的固定 `height(56.dp)` 改为 `heightIn(min = 56.dp)`；最终包复验统计副标题与搜索页同一顶栏，不宣称完整大字号 / 无障碍矩阵通过。
- 最终门禁 38 套件 / 421 用例通过；设备只用既有 124 词样本，显示 100 词已达到、500 词还差 376、1000 词还差 876。精确阈值与撤销等边界属于 JVM 验证；分包证据、真实备份合并、终态和未跑项见下方及 [自测报告 §16](docs/自测报告.md)。本轮不新增挑战玩法、义项模型、会话备份或分层调度。

## 1.15 新增（历史）

- 详情页「修订与笔记」或长按拿起后的「修订/笔记」区，可编辑释义、例句、例句翻译、助记与个人笔记。个人内容独立保存、跨词库共享，不改词库原文；支持逐项恢复原文和全部恢复原文（保留笔记），显式留空不会回退原文。
- 保存立即刷新同一张卡片；取消或返回会保护未保存草稿。抽屉「个人笔记」默认开启，只控制卡片背面显示。编辑不评分、不改排期，编辑期间暂停有效学习计时。
- 拼写时打开当前词的编辑器或详情只标记已看答案，不自动写尝试；之后显式检查不能计为首次拼对。修复长按斜向拖动被翻面或背面滚动抢走的问题。
- 数据库升至 v10、备份升至 schema 9。完整备份 31 个设置键、自动快照 20 个，均包含个人内容与笔记显隐；合并冲突逐词选择整份本机或备份内容，不按时间戳静默覆盖。旧备份合并保留个人内容，替换会清空个人内容并先保存本机快照。CSV 与词库包不带私人修订、笔记。
- 最终布局包全量 38 套件 / 410 用例通过；设备详细编辑证据属于早期 `d98e…`，备份/快照/设置、拼写预览、冲突选择与恢复证据属于历史 `565aff…`。最终 `f3c831d8…` 仅做布局、137 字符滚动、翻面、拿起→编辑器/取消及 UI 清理回归，具体分包范围与未跑项见 [自测报告 §15](docs/自测报告.md)。无 `INTERNET` 权限，既有提醒开关不被本功能改变。

## 1.14 新增（历史）

- 统计页分为今日、连续天数、学习日历、词库覆盖、记忆质量五模块；自定义支持显隐、长按排序与边缘自动滚动、上下移按钮、保存 / 取消及恢复默认布局。
- 日历可选 8 / 12 / 26 周、周一 / 周日起始、不同单词数（`WORDS`）/ 学习次数（`ATTEMPTS`，含拼写）/ 有效时长（`TIME`），与每日目标和打卡共享零点 / 凌晨 4 点分界；日期明细可精确跳转当天学习记录。
- 覆盖可看当前或全部词库，各词库用一条堆叠条呈现未学 / 学习中 / 已掌握，掌握代理阈值为 21 / 30 / 60 天。质量默认折叠，可看近 7 / 30 / 90 天；评分是自评而非客观正确率，拼写正确率独立显示且可隐藏。
- 修复日期与评分聚合遗漏 `GROUP BY`；排除撤销事件，时长每条最多计 `120000 ms` 后求和，历史 `NULL` 与实测 0 明确区分。数据库仍 v9、备份仍 schema 8，不新增权限、不改变排期或主动开启提醒。
- 完整备份已确认 30 个设置键，统计对象与自定义导出一致，UI 合并恢复已带回非默认统计选项并核对学习数据；恢复前自动快照实读 19 个设置键，保留恢复前的默认统计配置；完整备份与自动快照均已通过独立校验和、精确值比较及篡改负控。完整证据与未跑项见 [自测报告 §14](docs/自测报告.md)。

## 1.13 新增（历史）

- 每日目标增加「词数 / 时长 / 两者都要」三种口径，默认仍为词数；时长预设关闭 / 5 / 10 / 20 分钟，默认参数 20 分钟，自定义 0..600。选择时长模式不会连带开启提醒。
- 只累计前台刷卡时间；抽屉、详情、操作弹窗、后台与载入期间暂停，拼写不计入。评分提交后才计入目标；暂停时未提交的累计毫秒随本机续读保存。统计对每条事件最多计 2 分钟，原始毫秒不截断；更正不重复计时，撤销后排除。
- 历史记录没有时长就保持 `NULL`，不补造数据；启用时长口径以前或全天没有时长记录时只豁免时长条件，「两者都要」仍检查词数。补偿只改词数门槛，时长模式明确不受补偿打卡开关影响。
- 数据库升到 v9（事件增加可空 `duration_ms`），备份升到 schema 8；完整导出 29 项设置、自动快照 18 项，新增模式与分钟数都可恢复，本机时长启用日不进备份。
- 33 个 JVM/SQLite 套件、324 个用例通过，release 构建成功、无 `INTERNET` 权限。已验证 v8→v9 升级既有数据不变、计时封顶、抽屉/后台停表、撤销恢复、三种口径及真实备份合并往返；设备证据与未跑项见自测报告第 13 节。

## 1.12 新增（历史）

- 抽屉新增「提醒」节，把「应用会不会主动打扰你」集中到一处：**两级开关**（「主动提醒」总开关 + 「每日复习提醒」渠道开关，任意一级关闭都不排闹钟也不发通知）、**四档时刻**（08:00 / 12:30 / 20:00 / 22:00）、**三种表现**（声音 / 震动 / 顶部横幅，独立勾选；通知栏始终有这一条，三项只决定它多显眼）。
- **所有主动提醒默认关闭**，新装、升级、恢复备份后都不会突然开始提醒；提高补偿强度、开启严格模式、改每日目标都不连带打开提醒（`core/ReminderPolicy.kt` 有遍历全组合的用例证明「除两级开关外没有字段能打开通知」）。总开关关闭时渠道开关置灰但保留勾选，时刻与表现两行整体隐藏。
- 通知权限只在用户打开渠道开关时申请，拒绝就提示「未授予通知权限，提醒无法显示」并保持关闭；总开关不弹权限。表现方式改动会**重建通知渠道**（Android 8 后渠道不可改，规格编进 id `ciyi_reminder.<优先级>.<声音>.<震动>`），并清理本应用命名空间下的旧渠道，包括 1.11 之前那条不带后缀的。
- 每日闹钟 `setInexactRepeating(RTC_WAKEUP, …, INTERVAL_DAY)`，已过点自动顺延次日同一时刻（设备实读 20:00 / 22:00 → 当天，08:00 → 次日）；通知在触发时刻重新判定状态，所以按旧状态排下的闹钟到点也不会替用户保留打扰。开机后用显式组件广播 `BootReceiver` 验过复活正负对照。
- **修复**：升级 1.12 后原本开着的提醒被静默停掉——总开关是新增 prefs 键，而「首次继承渠道开关」的迁移当时只写在 `MainViewModel` 里，闹钟与渠道走的 `Reminder.stateOf` 读到 false。现在迁移规则收进 `ReminderPolicy.migrateMaster` 并由 `stateOf` 承载，界面与调度共用同一读数，老设备升级后无需重新打开开关。
- 备份语义：**五项参数（时/分/声音/震动/横幅）跟着备份走，两级开关不跟着走**——换设备或恢复旧备份后仍要用户自己打开提醒。`settings` 从 22 键增至 27 键；DB 仍 v8、备份仍 schema 7。设备上用两份参数不同的真实导出跑完整合并导入，参数、渠道 id、闹钟时刻三处同步改变，而学习数据 293 事件 / 124 进度 / 173 评分记录全部不变。
- 32 个 JVM/SQLite 套件、272 用例通过（新增 `ReminderPolicyTest` 20 例）；APK 1.12.0 / versionCode 13，10,275,190 字节，SHA-256 `724c1526…`，无 `INTERNET` 权限。仍未验：真实到点自动弹通知、声音与震动的听感振感（模拟器无音频与马达）、替换恢复分支对提醒五项的处理、勿扰模式组合、真机。

## 1.11 新增（历史）

- 抽屉「每日目标」节加了第四行「漏学补偿」：一条 0..4 档滑条，读数直接写**今天多学几个词**和欠账来源（「今天多学 5 个 · 近 30 天欠 8 个（来自 1 天）」），默认中间档；强度 0 是「不追加任务 · 仍欠 8 个」，欠账照实显示但不加压。
- 追加量不会超过真实欠账：按刻度该档是 10 个时，设备实读 8 个（当天只欠 8）；把每日目标改成 100 词，同一档右端标签「每天多学 100 个」而读数 98 个。不抹除已学成果、也不无限加压。
- 欠账只算近 30 个业务日内「学过但没学够」的差额；学满或没学都不算，目标关闭与政策生效日之前的天都不欠。逻辑在 `core/Backlog.kt`（纯函数，18 个 JVM 用例）。
- 开关「补偿计入打卡」默认关：保底完成即打卡，补偿只是一行提示。开启后今天目标 = 每日目标 + 追加量才算打卡，**只抬今天**，历史天与连续天数不变。开关副标题、统计页目标环、刷词页顶栏三处数字实测一致（150 / 还差 29 / 今日 121 / 150）。
- 新键 `backlog_intensity`、`strict_makeup` 进 prefs、备份导出、备份导入与自动快照四处；DB 仍 v8、备份仍 schema 7，缺键旧备份按当前值处理不回填。设备实测导入后档位与开关回来，导入 schema-6 旧备份后本机三键不变。
- 顺带修掉两个数据层缺陷：① 备份是本机历史前缀时合并仍每次多补一批 BASELINE 锚点；② 更严重的——锚点会把排期**回写成备份里的更旧状态**（设备夹具 14 个词 85 个字段被退回去）。现在锚点只记账、不写进度，两个修复各带一个用例并做过破坏性对照。
- 31 个 JVM/SQLite 套件、252 用例通过；APK 1.11.0 / versionCode 12，SHA-256 `46bc60df…`，无 `INTERNET` 权限。设备实测覆盖五档读数与裁剪、跨量级裁剪、严格模式三处一致、冷启动持久化、两键备份往返正负对照（详见 `docs/自测报告.md` 第 11 节）。仍未验：②那个分支的设备级复现（需要第二台机器的真实备份）、多周真实欠账规模、严格模式与补签同开时点格子、提醒设置（下一切片）、真机。

## 1.10 新增（历史）

- 抽屉新增「每日目标」节（在「学习」之后、提醒之前）：今日达标词数 关闭 / 5 / 10 / 20 / 自定义（默认 10，自定义只收 0..500）、一天从几点算起 零点 / 凌晨 4 点（默认零点）、每月补签次数 关闭 / 1 / 2 / 4（默认 2）。
- 打卡按**跨词库去重的不同单词**算：同一天四级学 6 个、六级学 5 个算 11 个；拼写尝试与 SWITCH / RESET / SOFTEN / BASELINE 事件不算学过。统计页其余模块仍是当前词库口径，页脚把两种口径分开写明。
- 口径为「从今天起算，历史天照旧承认」：启用日之前的日子只要学过就算达标，不回写历史数字，页脚注明生效日期。
- 统计页新增目标环（今日词数 / 达标转强调色 / 本月补签余额）与连续天数卡（当前 + 最长 + 14 格打卡条：实心 = 达标、描边 = 补签、浅色 = 学过没达标；点空格补签、点描边格取消）。达标只在刷词页顶栏给一行轻提示，不弹窗、不打断刷词。
- 规则收进纯函数 `core/DailyGoal.kt`，读数在 `data/DailyGoalStore.kt`（两者共 34 个 JVM 用例）；补签是新表 `streak_makeups`，只改展示口径、不伪造学习记录。DB 升到 **v8**、备份 schema 升到 **7**，缺该键的旧备份按空处理。
- 顺带修掉合并恢复每次多补一批 BASELINE 锚点的缺陷（同一备份每恢复一次事件表就涨 45 条）；现在锚点已就位就不再重复追加。
- 30 个 JVM/SQLite 套件、231 用例通过；APK 1.10.0 / versionCode 11，SHA-256 `fd06bd5b…`，无 `INTERNET` 权限。设备实测覆盖今日词数与独立 SQL 逐字一致、凌晨 4 点分界改变归属、补签与取消补签的额度与样式双向、三行刻度与自定义值持久化、备份导出导入含补签表的往返、v7→v8 覆盖升级 11 张表行数不变（详见 `docs/自测报告.md` 第 10 节）。仍未验：目标关闭档与额度 0 的整页样式、替换恢复对补签表的语义、真机。

## 1.9 新增（历史）

- 抽屉新增「新词与复习配比」滑块：只学新词 / 3∶1 / 1∶1 / **1∶2（推荐）** / 1∶3 / 只复习 六档吸附刻度，取代写死的「每 4 张新词插 1 张复习」。
- 滑块只改队列构成，不改到期时间：`core/StudyMix.kt` 是纯函数（配额 + 均匀散布），装载时按最大余数法分两侧名额，一侧词不够就让给「离目标差得更多」的一侧，单侧刻度不交叉填补；复习卡在队列里散布而非先新后复。
- 两个开关覆盖滑块：主页复习模式＝只复习，关掉「自动穿插复习」＝只学新词。每日新词/复习上限仍是硬约束，排在配比之前。
- 新键 `study_mix` 进 prefs、备份导出、备份导入（未知值回退推荐档）与自动快照四处；DB 仍为 v7、备份仍为 schema 6，旧备份照常导入。
- 28 个 JVM/SQLite 套件、194 用例通过；APK 1.9.0 / versionCode 10，SHA-256 `7788c40b…`，无 `INTERNET` 权限。设备实测覆盖六档新鲜装载组成与预测逐位吻合、切换刻度前后 `due_at` 之和不变、上限优先于配比、滑块读数与杀进程后持久化（详见 `docs/自测报告.md` 第 9 节）。仍未验：极端刻度下的追加装载、拼写模式在新队列代码下的回归；当年列为未验的「备份含 `newReviewMix` 的设备级往返」已在 1.10 随每日目标的备份往返顺带跑通（见第 10 节 10.5）。

## 1.7–1.8 新增（历史）

- 主页「刷卡 · 拼写」切换，各自续读；拼写改为字母格、键盘完成键、正确后可自动推进，四项选项可保存。
- 当前词库已学词按未练/薄弱优先；卡片夹可专项拼写，每十词小结，支持错词复练和放入默认夹。
- 多卡片夹与长按拿起；专项刷卡、拼写各自独立记录，不修改日常排期。
- 学习事件改判保留原时间和身份、重算后续事件；评分、续读与撤销凭据同一个 SQLite 事务，旧版无法验证的撤销明确拒绝。
- 「学习记录」页统一承载完整回看与改判：按词库、时间窗、单词或释义关键词、只看改过的筛选，点一条记录选择「纠正当时的误标」（保留原时间、不新增学习次数、留下改过痕迹并按当时重算排期）或「现在重新复习」（新增记录、按当下重算），已撤销的记录只能重练不能改判。
- DB schema 7、备份 schema 6：库内含学习事件、拼写日志与 `undo_stack`；撤销栈不进备份，恢复备份后撤销栈为空。备份恢复会清除续读队列，重新生成学习会话，不宣称逐界面完整恢复。
- 构建与 SQLite 回归、模拟器设备实测均已有读数：拼写选项与持久化、杀进程续读、只练错词、长按拿起落位、多卡片夹归属、横屏与大字号、备份导出与合并/替换/gzip 三种恢复、v6→v7 升级与撤销栈同事务、学习记录的筛选与两种改记录操作（含已撤销记录的拒绝路径）都实测通过，据此修出 6 处缺陷，并闭合「撤销凭据与评分提交不同事务」这一已知边界（详见 `docs/自测报告.md` 第 8 节与 `CHANGELOG.md`）。仍未测：v6 以前的跨 DB 版本升级全链、恢复后备份路径清栈的设备侧表现、悬停展开子扇区、磁盘满与慢速内容流、学习记录「载入更早的记录」分页按钮（设备夹具数据不足一页）；旧无响应问题未确诊。

## 1.6 新增（历史）

- **卡片手势重做**：翻面只查看，选择只暂存，上滑才提交；默认熟词，主动选择优先。正面上滑＝熟词并进入下一张；轻点正面弹出「模糊 / 生词」，点选后暂存并翻到背面；左右滑只翻面；背面可改选三档。底部一行小字实时说明「上滑记为 ×」。
- **回看与更正**：下滑回到上一张只回看、不自动撤销；在背面改选后再上滑会更正原记录（同一条记录改评分，不新增学习次数），没改就不重复记分。更正为熟词会撤掉尚未刷到的重现卡。
- **退出续读**：离开时记住当前卡片、正反面与尚未提交的档位，重新打开回到同一张；退出本身不提交评分。1.5 的阅读位置升级后首次启动自动接续。
- **正面词性**：「卡片字段 → 词性」默认开，在正面单词上方显示 v. / n. / adj. 等；关闭后词性回到背面释义里。

1.6 未新增任何权限，仍然没有 `INTERNET`；数据库结构不变（仍为 v4），1.5 数据直接沿用；备份设置新增 `showPos` 字段，旧备份照常恢复。

## 1.5 新增

- **FSRS-5 可选调度**：抽屉「学习 → 调度算法」在 SM-2（默认）与 FSRS-5 之间随时切换；两套状态独立保存，切换按目标算法重算到期，首次切换自动从另一算法播种，不重置进度。
- **Anki .apkg 导入**：「导入自定义词本」支持 .apkg，兼容新旧 Anki schema；自动剥离 HTML / 发音 / cloze 标记，第 1 字段为单词、第 2 字段为释义，其余按字段名匹配；不导入媒体。
- **词库包本地交换**：当前词库可导出为 ZIP 词库包；导入走差量合并，只补新增词与空字段，不覆盖已有内容、不重置进度。
- **主题色**：「外观 → 主题色」四套低饱和强调色（鼠尾草 / 雾蓝 / 陶土 / 灰李），浅深双套，小组件标题色随动。

1.5 未新增任何权限，仍然没有 `INTERNET`；数据库从 v3 增量迁移到 v4（progress 只加列），1.4 数据直接沿用。

## 1.4 新增

- **到期预览**：统计页新增「未来 7 天到期」柱状图，今天（含逾期）到未来第 6 天每天到期词数，按当前词库与核心词口径计算。
- **拼写练习**：抽屉「拼写练习」每轮从当前词库随机抽 10 个有释义的词，看释义（可听发音）拼单词；判定忽略大小写与首尾空格，「不会」直接看答案按错计；结束显示成绩与正确率，可再练一轮。练习不写入学习进度。
- **搜索历史与最近查看**：搜索页空查询时显示最近 8 条搜索历史（点按恢复查询、可清空）与最近 8 个查看过的词条（含学习状态）。
- **小组件放置前配置**：添加桌面卡片时先弹出配置页，为这一张卡片单独选择词库与「只显示核心词」；配置过的卡片不随应用内切换词库变化，未配置的旧卡片继续跟随当前词库。

1.4 未新增任何权限，仍然没有 `INTERNET`；数据库结构不变（仍为 v3），1.3 数据直接沿用。

## 1.3 新增

- **深色模式**：抽屉「外观 → 界面主题」可选跟随系统 / 浅色 / 深色；整套色板（背景、卡片、文字、开关、标签）随主题切换，状态栏与导航栏图标明暗同步。
- **横屏与宽屏**：不再锁竖屏；横屏时单词卡改为左右双栏（左词右释义），宽屏内容居中限宽 600dp；系统大字号下各栏高度自适应不裁切。
- **收藏词**：词条详情右上角星标收藏，抽屉「收藏词」集中列出（按收藏时间倒序），可在列表或详情中取消；收藏随 JSON 备份导出与恢复。
- **桌面小组件**：「词忆 · 今日复习」桌面卡片（minWidth 180dp / minHeight 48dp，约 2~3 列 × 1 行），显示当前词库待复习数与今日已复习数，点按打开应用；随主题切换配色，评分 / 换词库 / 导入 / 恢复后自动刷新。

1.3 未新增任何权限，仍然没有 `INTERNET`；数据库从 v2 增量迁移到 v3（新增 `bookmarks` 表），旧数据不丢。

## 1.2 新增

- **学习统计**：每日目标环与连续天数（当前 / 最长 + 14 格打卡条，可补签与取消补签，按跨词库去重的不同单词算）、今日新学/复习数、30 天复习热力图、30 天三档自评分布、已掌握词数（复习间隔 ≥ 21 天）；除目标与打卡外，其余模块按当前词库与「只学核心词」筛选。
- **搜索词条**：顶部搜索入口，按单词前缀或中文释义检索，可切换「全部词库」，结果显示学习状态；点开词条详情可看音标、释义、例句、助记、所属词库、学习进度与最近 8 次评分。
- **每日上限**：可设置每日新词上限（不限 / 10 / 20 / 50）与复习上限（不限 / 50 / 100 / 200），达到上限当天提示「明天再来」。
- **本地提醒**：每日固定时间本地通知（AlarmManager，不联网），可选 08:00 / 12:30 / 20:00 / 22:00；重启后自动恢复，Android 13+ 首次开启时申请通知权限。
- **难词处理**：遗忘 ≥ 8 次的词集中列出，可一键降低难度（EF −0.25、间隔改为 1 天并立即可复习）、重置进度或临时忽略（可随时恢复）。
- **词库管理与导出**：自定义词库可重命名；新增「导出当前词库 CSV」，12 列含全部词条字段与学习进度，UTF-8 BOM 编码，可直接用 Excel 打开，也可原样重新导入。

1.2 新增的权限只有 `POST_NOTIFICATIONS`（Android 13+ 提醒）与 `RECEIVE_BOOT_COMPLETED`（重启后恢复闹钟），仍然没有 `INTERNET`。

## 1.1 新增

- **数据模型拆分**：全局 `lexicon` + `bank_words`，同一个词在多个词库共享一条词条与一份学习进度；v1 数据库自动增量迁移，旧表改名为 `*_v1_backup` 保留。
- **核心词分层**：每个词条标记 `tier=1`（核心）/ `tier=2`（扩展），可只学核心词；每个词库至少 3,000 词。
- **撤销标记**：提交后 5 秒内可撤销，最多 20 步，重启后仍可撤销；1.6 起也可下滑回看后改选更正。
- **导出 / 恢复**：JSON 备份（含 SHA-256 校验），恢复前预览，支持合并或替换，写入前自动快照；每次重置/删除/恢复前自动快照，保留最近 3 份。
- **离线发音**：系统 `TextToSpeech`，0.7× / 1.0× / 1.2× 三档语速，无网络权限；系统无语音引擎时隐藏按钮并在设置中说明原因。

## 开发包与验收

### 1.17.7 历史验收（1.18.x 的当前交付见上文「当前开发版」，本段不代表其重跑）

那一轮的交付副本为 `dist/ciyi-1.17.7-dev.apk`（1.17.7 / versionCode 25），10,422,646 字节、SHA-256 `96221e79d540b9f0484016f50ad868f936137684e177925fbfa9e845afb9a266`；最终构建日志 [output/build78-final.log](output/build78-final.log) exit 0。测试 XML 汇总为 40 套件 / 454 用例，失败 / 错误 / 跳过均 0，包含新增 `MeaningLayoutTest` 25 例。变异证据在 [output/mutation78/](output/mutation78/)：baseline 25 例全绿、noop 19 例失败、semicolon 20 例失败。

最终 APK 已安装，安装字节与交付副本相同；新 APK 含 `MeaningLayout` 描述符，而 1.17.6 对照包不含该描述符。权限集合不变、无 `INTERNET`；DB 仍 v10、备份仍 schema 9，不改设置、调度、提醒或挑战玩法。功能仅限刷词卡片背面与完整词条详情的释义显示分行，原文及编辑、搜索、拼写、导出路径不变。当前报告见 [自测报告 §26](docs/自测报告.md)；上述门禁与包身份不等同于全设备验收或所有功能无回归。独立设备核验 [output/device78-verification.log](output/device78-verification.log) 为 48/48、exit 0；[自检档](output/device78-selftest.log) 41/48、exit 1，7 项预期失败。原文、个人修订、空值回退、两档字号及长文尾行均在本轮范围内；测试数据库 / 偏好已逐字节恢复，字号回到 1.0。

### 1.17.6 上一版历史验收（不代表 1.17.7 重跑）

当时产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.6 / versionCode 24），交付副本为 `dist/ciyi-1.17.6-dev.apk`，10,406,262 字节、SHA-256 `29060cd68420afabe4d29ba9f08e0aa3bc9421095b2ff4590e1f4fd9b76e5399`；字节数与 1.17.3 / 1.17.4 / 1.17.5 相同纯属巧合，版本身份只认哈希。本轮走一键入口 `./build-apk.sh`，日志 [output/gate-1.17.6b.log](output/gate-1.17.6b.log)：`BUILD SUCCESSFUL in 2m 34s`、`76 actionable tasks: 76 executed`；新增 7 条 JVM 用例后合计 39 套件 / 429 用例，失败 / 错误 / 跳过均 0。DB 仍 v10、备份仍 schema 9、设置键数不变（完整备份 31 键 / 自动快照 20 键）、无新增权限、无 `INTERNET`。

本轮为了证明新用例不是摆设，做了两条变异对照，这会改动 `src/main` 的源码，所以产物身份不能沿用变异前的说法：还原后的 `ResumeSummary.kt` 与变异前逐字节相同（脚本比对），随后复跑一键入口 [output/gate-1.17.6c.log](output/gate-1.17.6c.log)（`BUILD SUCCESSFUL in 43s`、`76 actionable tasks: 3 executed, 2 from cache, 71 up-to-date`）产出的 APK 与交付件字节相同。这里那串 `up-to-date` 恰好是正向证据——Gradle 按输入内容哈希判定「源码没变」，而它复现出了同一个哈希。

设备与产物证据由 [output/verify-device77.cjs](output/verify-device77.cjs) 统一核验，结果 [output/device77-verification.log](output/device77-verification.log) 为 40/40 通过、exit 0：交付件与 `emulator-5554` 上在跑的 `base.apk` 字节相同且 `versionName=1.17.6 versionCode=24`；四趟取证（真数据 / 对照 × 1.0× / 2.08×）齐全；设备读到的整串由 `study_resume` 原文在核验脚本里独立重算后逐字相等，三个采样时刻只允许计时不同；夹具把五个分项都真跑到（`sessions=2 feedCards=80 staged=1 spellWords=60 pending=1 millis=2416543`）；行盒落在正文容器可见区内且离裁剪边有距离（1.0× 80px / 2.08× 264px，2.08× 首屏被裁、需下滑 2 次）；墨迹四向余量 11 / 8 / 1 / 3px 与 23 / 17 / 3 / 3px、不出字面盒；常量说明句盒高 200 → 536px（2.68×）、读数行墨迹 131 → 578px（4.41×）证明随字号长高。

反向对照与自检：`CONTROL-ABSENT` 在删空会话表的对照趟判「对话框仍在、删除当场为 0 行、这一行整条不在」；`COUNTER-CONTROL` 让同一个计数器在真数据帧读到 1、对照帧读到 0；`NEVER-EXISTING` 用从没写过的近邻串「个已完成会话」两趟都 0 次；`CONTROL-VALID` 判被删的那批行按同一口径确实凑得出读数；`CONTROL-REPERSIST` 核对对照趟里回写的那 1 行确实是应用自己写的（scope 在被删集合、uid 序列逐位相同、差异只在 `durationMs`）；`APK-STRING` 拆交付 APK 数 dex 里的串片段（只认 `TOTAL` 行，字符串落在 `classes2.dex`）。`--self-test` 把余量门限 1→60px、离裁剪边 ≥0→≥400px、缩放比 1.9→9、期望串换成不会出现的串，**8 项转红**（[output/device77-verification-selftest.log](output/device77-verification-selftest.log)）。

数据足迹：四趟 `learning_events` 304 / `review_log` 173 / `undo_stack` 0 / `lexicon` 7830 前后一致，取证只点「取消」，`shared_prefs` 逐字节回到 `8867898e…`（提醒 22:00 等夹具未动），`study_resume` 回到本轮开始前快照，`font_scale` 测完回 1.0。未验收：2.08× 下这行的可发现性（要靠下滑）没有做用户测试；「确认恢复之后确实放弃」这条链路本轮没重跑（1.14 已实测）；浅色主题、≥3.0× 极端缩放、横屏、真机、TalkBack 播报。

### 1.17.5 历史验收（不代表 1.17.6 重跑）

当前产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.5 / versionCode 23），交付副本为 `dist/ciyi-1.17.5-dev.apk`，10,406,262 字节、SHA-256 `ee63fa48566bd9daeb3760748d160892e7e2763037c2780bede0a73a473eb90a`；字节数与 1.17.3 / 1.17.4 相同纯属巧合，版本身份只认哈希。本轮走一键入口 `./build-apk.sh`，日志 [output/build-1.17.5.log](output/build-1.17.5.log)：`BUILD SUCCESSFUL in 1m 40s`、`76 actionable tasks: 15 executed, 61 up-to-date`，38 套件 / 422 用例、失败 / 错误 / 跳过均 0。时间戳链实测：源码 `CiyiDrawer.kt` 改于 `2026-11-18T12:53:20Z`、版本号 `12:54:15Z`，最新一份测试 XML `12:59:07Z` 晚于两者，交付副本 `13:00:14Z` 晚于 XML。这一趟里 `compileReleaseKotlin` 是 `UP-TO-DATE`（同源码在本会话更早一趟已编过，那之前还有一次并发构建把中间产物搞坏），所以产物身份不靠日志说话，由 `APK-STRING` 直接拆开交付 APK 数 dex 里的串来定。权限集合不变，无 `INTERNET`。

设备与产物证据由 [output/verify-device76.cjs](output/verify-device76.cjs) 统一核验，结果 [output/device76-verification.log](output/device76-verification.log) / [verify76.json](output/tmp1717/verify76.json) 为 38/38 通过、exit 0：三帧取证 JSON 齐备；每帧 A/B dump 现场重算签名逐字符相同（74 / 75 / 41 节点）且 PNG 在盘；整行四节点齐全（标题 + 副标题 + 两个 chip）；副标题逐字为新串、整份抽屉 dump 含旧串=假、旧串片段计数两档均 0；两档 8 处墨迹读数下缘全部留在自己盒内（12~46px）且横向无溢出、贴线（≤3px）0 处；四个节点盒高比 2.09 / 4.18 证明这一行随字号长高而非固定 dp 容器；`SELECTION-VISIBLE` 用像素证明恰好一个 chip 是 sage 强调色且它是 SM-2；`ALGO-UNTOUCHED` 读三份 prefs 快照与现装的 `algo_mode=SM2`；装机字节与交付件一致、`versionName=1.17.5 versionCode=23`、数据足迹 304/173/0、`font_scale` 回 1.0、`shared_prefs` 逐字节还原回 `8867898e…`。反向对照三条（1.17.4 旧帧旧串在场、同一计数器在旧帧读到 1、交付 APK 的 dex 里新串片段 1 次 / 旧串片段 0 次 / 一条从没存在过的对照串 0 次）与 `--self-test` 一趟 16 项转红（exit 0）见 [device76-selftest.log](output/device76-selftest.log)。

设备实测在专用 AVD `ciyi_test` / `emulator-5554`：1.17.4→1.17.5 覆盖安装前先在旧字节上取了一帧反向对照（旧串在、新串缺席），本轮对 chip 只读不点，因此 `algo_mode` 未变、`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与起点相同。截图对照：[改口前 100%](docs/shots/v1175/before-100-algo-row.png) / [改口后 100%](docs/shots/v1175/after-100-algo-row.png) / [改口后 208%](docs/shots/v1175/after-208-algo-row.png)。验收限制：真机、TalkBack 读屏、浅色主题下的选中字色判据、≥3.0× 极端缩放、横屏未运行；点击 FSRS chip 后的选中态转移未测（与「本轮不动调度」的取证前提冲突，故留作后续单独一趟）。

### 1.17.4 历史验收（不代表 1.17.6 重跑）

当前产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.4 / versionCode 22），交付副本为 `dist/ciyi-1.17.4-dev.apk`，10,406,262 字节、SHA-256 `186329d4471b5353c87c4627b2b01e47f7d40f938d35200864920fc42c4498c0`；它与 1.17.3 的副本字节数相同纯属巧合（详见 [自测报告 §22.3](docs/自测报告.md#223-第一版修法是死的本轮最该留的一条)），内容哈希不同。本轮走一键入口 `./build-apk.sh -q`，exit 0，日志 [output/gate-1.17.4.log](output/gate-1.17.4.log) 只有 4 行（静默模式不落 gradle 标准输出），因此门禁读数从测试结果目录聚合而不取自日志：38 套件 / 422 用例、失败 / 错误 / 跳过均 0，最新一份测试 XML 的时间戳 `2026-11-17T17:29:24Z` 晚于源码改动 `17:27:21Z`、交付副本 `17:31:10Z` 晚于 XML。权限集合不变，无 `INTERNET`。

设备与产物证据由 [output/verify-device74.cjs](output/verify-device74.cjs) 统一核验，结果 [output/device74-verification.json](output/device74-verification.json) 为 29/29 通过：取证帧齐备、修复前箭头文本盒与按钮盒同高 132px、修复前墨迹下缘余量 ≤1px 且高 ≤71px、修复后 2.08× 文本盒与按钮盒都长到 >152px、墨迹高 ≥72px 且余量 ≥3px、箭头不越出视口、模块名右缘与按钮左缘不交叠、1.0× 文本盒 / 按钮盒 / 墨迹三项逐项未变、`pm path` + `sha256sum` 的设备字节与交付字节一致、版本号、权限、`font_scale` 与偏好哈希、数据足迹。`--self-test` 那趟把阈值改成不可能满足的值，24/29、5 项转红、exit 1（[output/device74-selftest.json](output/device74-selftest.json)）。墨迹只量「扫得到墨」的箭头：禁用态字形暗到过不了亮度阈值会被自动筛掉，所以不必按行序猜哪支是禁用的。

设备实测在专用 AVD `ciyi_test` / `emulator-5554`：1.17.3→1.17.4 覆盖安装，本轮只翻页与截图、不刷卡，`learning_events` 304 / `review_log` 173 / `undo_stack` 0 与起点相同，`shared_prefs` SHA-256 仍为 `8867898e…`（提醒 22:00 等夹具未被改动），测完 `font_scale` 回 1.0。截图对照：[修复前 208% 箭头](docs/shots/v1174/before-208-arrows-clipped.png) / [修复后 208% 箭头](docs/shots/v1174/after-208-arrows-full.png)、[无效修法 208% 箭头](docs/shots/v1174/inert-attempt-208-arrows.png)、[修复前整页](docs/shots/v1174/before-208-layout.png) / [修复后整页](docs/shots/v1174/after-208-layout.png)、[修复前 100% 箭头](docs/shots/v1174/before-100-arrows.png) / [修复后 100% 箭头](docs/shots/v1174/after-100-arrows.png)。验收限制：真机、TalkBack 读屏、按钮命中区新增高度的实际可点性、3.0× 以上极端缩放、横屏未运行；**其余 28 处候选的设备实测已由 [自测报告 §23](docs/自测报告.md#23-73-大字号候选站点的设备实测字号未知与固定-dp-容器账本2026-11-18) 补齐**（核验 [output/verify-device75.cjs](output/verify-device75.cjs) 45/45、`--self-test` 4 项裁剪判据转红、exit 0）。

### 1.17.3 历史验收（不代表 1.17.4 重跑）

当时的产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.3 / versionCode 21），交付副本为 `dist/ciyi-1.17.3-dev.apk`，10,406,262 字节、SHA-256 `3152b31e1e9da3bcf3bbc9b1c70668a4485b83b60ef3cef5a15052739de001e8`。门禁 [output/gate-1.17.3.log](output/gate-1.17.3.log)：`BUILD SUCCESSFUL in 3m 52s`、38 套件 / 422 用例、失败 / 错误 / 跳过均 0。核验 [output/verify-device71.cjs](output/verify-device71.cjs) 为 29/29 通过，`--self-test` 翻转 13 项、exit 1；数据足迹与偏好哈希同样回到起点。截图在 [docs/shots/v1173/](docs/shots/v1173)。

### 1.17.2 历史验收（不代表 1.17.4 重跑）

当时的产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.2 / versionCode 20），交付副本为 `dist/ciyi-1.17.2-dev.apk`，10,406,262 字节、SHA-256 `e9e48617d9e9eda5bd8a69a576295b6b388d24888cc9f368cf4ea25e6bf5b8f7`。本轮走一键入口 `./build-apk.sh` 构建并复制交付副本，日志 [output/gate-1.17.2.log](output/gate-1.17.2.log)：`BUILD SUCCESSFUL`、`76 actionable tasks: 13 executed, 63 up-to-date`（`compileDebugKotlin` / `compileReleaseKotlin` / `compileDebugUnitTestKotlin` / `testDebugUnitTest` 四个本轮都实际执行，已被核验脚本逐条查过）、38 套件 / 422 用例、失败 / 错误 / 跳过均 0、`grep -c "^w: "` = 0。按 [自测报告 §17](docs/自测报告.md#17-一键构建入口修复与产物不可复现2026-11-17) 的口径，该哈希只绑定这一次构建，重建会得到不同哈希。权限集合不变，无 `INTERNET`。

设备与产物证据由 [output/verify-device70.cjs](output/verify-device70.cjs) 统一核验，结果 [output/device70-verification.json](output/device70-verification.json) 为 32/32 通过：修复前 1.31× 单列的取证、修复后 1.0× / 1.31× / 1.5× 两列且列左缘相同、第一列文字不越进第二列、2.08× 按规则单列、1.0× 六个标题 / 单位盒与修复前逐像素相同的零位移对照、被否中间修法确实缩水的反例、徽标边框盒 = 文本盒 + 固定内边距的盒模型、墨迹未被裁切且宽度不变、抽屉「拼」字形墨迹在 2.0× 相对 1.0× 同比放大（1.93 倍，越过旧固定盒的 55px 上限）、`pm path` + `sha256sum` 的安装字节比对、偏好哈希与 `font_scale` 复原、门禁读数。`--self-test` 那趟翻转 20 项期望，得 12/32、exit 1；跑完必须再执行一次不带参数的命令还原 JSON（本文读数即还原后的那一次）。

设备实测在专用 AVD `ciyi_test` / `emulator-5554`：1.17.1→1.17.2 覆盖安装后 `versionCode=20 versionName=1.17.2`，本轮只翻页与截图、不刷卡，因此 `learning_events` 304 / `review_log` 173 / `undo_stack` 0 与起点相同，词库 6 / 词条 7830 不变，`shared_prefs` SHA-256 仍为 `8867898e…`（提醒 22:00 等夹具未被改动），测完 `font_scale` 回 1.0。截图前后对照：[修复前 131% 统计](docs/shots/v1172/before-131-stats.png) / [修复后 131%](docs/shots/v1172/after-131-stats.png)、[修复后 150%](docs/shots/v1172/after-150-stats.png)、[修复后 208%](docs/shots/v1172/after-208-stats-scrolled.png)、[修复前 208% 徽标](docs/shots/v1172/before-208-pill-3x.png) / [修复后 208% 徽标](docs/shots/v1172/after-208-pill-3x.png)、[修复前 100% 徽标](docs/shots/v1172/before-100-pill-4x.png) / [修复后 100% 徽标](docs/shots/v1172/after-100-pill-4x.png)。验收限制：真机、TalkBack 读屏、3.0× 以上极端缩放、横屏下的列数判定、助记标签等未圈选的容器均未运行。

### 1.17.1 历史验收（不代表 1.17.2 重跑）

当前产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.1 / versionCode 19），交付副本为 `dist/ciyi-1.17.1-dev.apk`，10,406,262 字节、SHA-256 `5b31950e4b4de17fade705444663380c7eac115857c8638c52196b1f018d3dac`。本轮走一键入口 `./build-apk.sh` 构建并复制交付副本，日志 [output/gate-1.17.1.log](output/gate-1.17.1.log)：`BUILD SUCCESSFUL in 3m 26s`、`76 actionable tasks: 76 executed`、38 套件 / 422 用例、失败 / 错误 / 跳过均 0、`grep -c "^w: "` = 0。按 [自测报告 §17](docs/自测报告.md#17-一键构建入口修复与产物不可复现2026-11-17) 的口径，该哈希只绑定这一次构建，重建会得到不同哈希。权限集合不变，无 `INTERNET`。

设备与产物证据由 [output/verify-device69.cjs](output/verify-device69.cjs) 统一核验，结果 [output/device69-verification.json](output/device69-verification.json) 为 27/27 通过：三档字号的"修复前夹钳 / 修复后释放"成对断言、图标列与标题列正间距、两条副标题逐字完整与折行、1.0× 无位移对照、`pm path` + `sha256sum` 的安装字节比对、偏好哈希与 `font_scale` 复原、门禁读数。`--self-test` 那趟翻转 DEVICE-APK-SHA / APK-SHA / PREFS-UNCHANGED / FONT-RESTORED 四项期望，得 23/27、exit 1；跑完必须再执行一次不带参数的命令还原 JSON（本文读数即还原后的那一次）。

设备实测在专用 AVD `ciyi_test` / `emulator-5554`：1.17.0→1.17.1 覆盖安装后 `versionCode=19 versionName=1.17.1`，事件 302→304（新增 2 条均为测试刷卡且都已 `revoked`），`review_log` 173→173，`undo_stack` 终态 0，词库 6 / 词条 7830 不变，`shared_prefs` SHA-256 与本轮起点相同（提醒 22:00 等夹具未被改动）。截图前后对照：[150% 抽屉](docs/shots/v1171/before-150-drawer.png) / [150% 图标](docs/shots/v1171/before-150-icon.png)、[200% 抽屉](docs/shots/v1171/before-200-drawer.png) / [200% 图标](docs/shots/v1171/before-200-icon.png)、[修复后 150%](docs/shots/v1171/after-150-drawer.png)、[修复后 200%](docs/shots/v1171/after-200-drawer.png)、[修复后 100% 对照](docs/shots/v1171/after-100-drawer.png)。验收限制：真机、TalkBack 读屏、非标字号档（1.31× / 2.08×）与 3.0× 以上极端缩放、抽屉以外的固定尺寸容器（统计页今日指标格、卡片「记」徽标）、多设备并发写同一库均未运行。

### 1.17.0 历史验收（不代表 1.17.1 重跑）

当时的产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.17.0 / versionCode 18），交付副本为 `dist/ciyi-1.17.0-dev.apk`，10,406,262 字节、SHA-256 `e24559a55261f1d7335a54754a619e7a3d57341ece4634221499507abce9cdba`，与当时 `emulator-5554` / AVD `ciyi_test` 已安装包一致。该哈希只绑定那一次构建。权限集合不变，无 `INTERNET`。

最终门禁 [output/gate-1.17-header.log](output/gate-1.17-header.log)：38 套件 / 422 用例，失败 / 错误 / 跳过均 0，76 个任务全部执行，耗时 1m45s，无 Kotlin 警告。变异对照 [output/gate-1.17-mutation.log](output/gate-1.17-mutation.log)：`9 tests completed, 4 failed`、`BUILD FAILED`，恢复源码后重跑通过。设备与产物证据由 [output/verify-device68.cjs](output/verify-device68.cjs) 统一核验，结果 [output/device68-verification.json](output/device68-verification.json) 为 27/27 通过，含 3 项负对照、`pm path` + `sha256sum` 取到的设备安装字节比对，以及一趟 `--self-test` 失败对照（25/27、exit 1）。

设备实测在专用 AVD `ciyi_test` / `emulator-5554`：1.16→1.17 覆盖安装后读数 124 已学 / 297 事件 / 173 复习记录 / 撤销栈 0 / schema v10 不变。故障注入方式是直接向 `undo_stack` 写一条事件表里查不到 `event_key` 的凭据（命令见 [§18.4](docs/自测报告.md#18-117-撤销凭据逃生口2026-11-17)），据此复现守卫拒绝、验证失败态抽屉、放弃动作与放弃后仍可正常撤销。截图：[失败态抽屉](docs/shots/v117/01-undo-error-drawer.png)、[撤销成功反馈](docs/shots/v117/03-undo-success-caption.png)、[放弃反馈](docs/shots/v117/04-discard-caption.png)、[栈空整行消失](docs/shots/v117/05-stack-empty-no-undo-row.png)。

升级前后数据库 dump 的差异只落在 `learning_events` / `study_resume` / `sqlite_sequence`：事件 297→302（5 条均为本轮测试刷卡且都已 `revoked`），`review_log` 173→173，`undo_stack` 0→0，词库 6 / 词条 7830 不变，`shared_prefs` 前后 SHA-256 相同（提醒 22:00 等夹具未被改动）。当时的验收限制：真机、TalkBack 读屏、多设备并发写同一库、把守卫拒绝做成自动重试均未运行；「200% 字号下失败副标题折行」一条已在 1.17.1 补跑并关闭（见 [自测报告 §19](docs/自测报告.md#19-1171-抽屉字形图标的大字号裁剪修复2026-11-17)）。

### 1.16 历史验收（不代表 1.17 重跑）

当时的产物为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.16.0 / versionCode 17），交付副本为 `dist/ciyi-1.16.0-dev.apk`。两份文件均为 10,406,262 字节、SHA-256 `4785c1e23409317147ee69c6f738959c524a53d4d4e0e4e703998e0ac5eb0055`，与当时 `emulator-5554` / AVD `ciyi_test` 已安装包一致；[output/delivery116-verification.json](output/delivery116-verification.json) 的 `pass` 为 true。权限集合不变，无 `INTERNET`。

最终门禁 [output/gate-1.16-header.log](output/gate-1.16-header.log)：38 套件 / 421 用例，失败 / 错误 / 跳过均 0，76 个任务全部执行，耗时 1m51s。[output/gate116-verification.json](output/gate116-verification.json) 核验测试结果晚于源码、无源码晚于 APK，并记录四个计数 / 新鲜度守卫负控。日志无 Kotlin 警告，仍有 Gradle 10 弃用与原生库符号剥离提示，不记作完全无警告构建。

设备证据分包，见 [自测报告 §16](docs/自测报告.md)：首轮 `6c55ddfe…` 覆盖旧五模块偏好升级、默认隐藏、取消、全隐藏及初次横屏；最终 `4785c1e2…` 覆盖重新启用并置顶排序、124 词三档读数、真实备份合并与配置恢复、旋转稳定后的横屏、1.5 倍字号统计副标题修复、搜索顶栏及卡片夹列表/夹内/详情/难词空态/学习记录五页补测（五页补测偏好字节相同，15 张非会话表不变）。最终包进程重启 PID `20779 → 22845`，`LaunchState: COLD` / `TotalTime: 5145 ms`（[output/restart116.json](output/restart116.json)）；这是单次观测，不是启动性能基准，也不将首轮或 1.15 的所有路径算成最终包重跑。

升级前先导出备份。本轮真实完整导出 `output/backup116.json` 为 2,918,816 字节，内容校验和 `7d3f3e1edee94c4d0308bca92dfed420c5cd64d589e7188f9f8c7d1de4357299`；独立核验 11 张备份表逐行一致、31 个设置键集合匹配，不代表逐值核对全部偏好。恢复前自动快照 `output/auto116.json.gz` 为 717,114 字节、20 个设置键，保存的是合并前默认隐藏的统计配置，而完整导出保存里程碑启用并置顶的配置；UI 合并后配置确已恢复。既有通用校验器 `output/verify-backup115.cjs` 本轮实际以这两份 **116 文件**为输入通过，结果分别见 [backup116-verification.json](output/backup116-verification.json) 与 [auto116-verification.json](output/auto116-verification.json)，不借用 1.15 的输出充当重跑。

最终经 UI 恢复默认布局：15 张非会话表与 `pre116` 基线精确一致；`study_resume` 按备份契约排除，恢复会清除旧续读，不宣称会话备份或全库字节一致。偏好仅 `statistics` 因规范化在 `order`、`hidden` 中加入 `MILESTONES` 而变化，其他偏好不变；既有提醒总开关 / 渠道开关仍 true，22:00、声音 / 震动 / 横幅仍 true，并非本轮主动开启。显示终态 `user_rotation=0`、`accelerometer_rotation=1`、`font_scale=1.0`。

最终截图：[里程碑读数](docs/shots/v116/final-milestones.png)、[1.5 倍字号](docs/shots/v116/final-large-font.png)、[稳定横屏](docs/shots/v116/final-landscape-verified.png)、[搜索顶栏大字号](docs/shots/v116/header-search-large.png)、[合并恢复后的里程碑](docs/shots/v116/restored-milestones.png)。`docs/shots/v116/final-landscape.png` 实际捕获旋转过程中的竖屏，**不是有效横屏证据**。

验收限制：设备阈值样本仅 124 词，未伪造学习数据；0 / 99 / 100 / 499 / 500 / 999 / 1000、时间边界、唯一事件撤销等由 JVM 用例覆盖，不冒充设备矩阵。真机、Canvas、TalkBack、故障注入、完整跨设备恢复、旧备份 × 设备阈值矩阵未运行。

### 1.15 历史验收（不代表 1.16 重跑）

1.15 当时的构建原件路径为 `app/build/outputs/apk/release/app-release.apk`（release 变体、debug 签名、1.15.0 / versionCode 16），交付副本为 `dist/ciyi-1.15.0-dev.apk`。当时两份文件分别核验为 10,406,262 字节、相同 SHA-256 `f3c831d8fdc60dc3167b142ffeada6710a7e3ac941610e717b6cd5296c789d3b`，无 `INTERNET` 权限；当时 `emulator-5554` / AVD `ciyi_test` 已安装包的 SHA-256 也一致，证据为 `output/delivery115-verification.json`。该构建原件路径和模拟器现已是 1.17，旧包读数只作历史对照。

最终门禁见 [output/gate-1.15-layout-final.log](output/gate-1.15-layout-final.log)：以 `--rerun-tasks --offline --no-daemon` 全量重跑，38 套件 / 410 用例，失败 / 错误 / 跳过均 0，76 个任务全部执行，耗时 1m46s。独立校验确认测试 XML 晚于源码、源码没有晚于 APK，并用四个反例验证计数与时间守卫。日志仍有 Gradle 10 弃用与原生库符号剥离提示，不宣称无警告。

升级前先导出备份。1.14→1.15 的 DB9→10 升级保持既有非会话表逐字段不变；个人内容初始为空。真实冲突合并分别保留本机和使用备份，学习数据不变；真实替换恢复核验了 11 张表的全部非 ID 字段与映射后的引用，进度 124、事件 297、评分 173、拼写 13 均保真。替换会重新分配内部 ID，恢复按设计清除续读与撤销栈，不宣称整个数据库字节相同或跨设备恢复草稿。

设备证据按三档记录，见 [自测报告 §15](docs/自测报告.md)：早期 `d98e…` 验证详细编辑、留空、恢复原文、笔记显隐、脏草稿取消、旋转及编辑停表；历史 `565aff…` 验证左右手斜向拿起/翻面/取消、拼写预览、新旧备份合并/替换、gzip 与篡改拒绝；最终 `f3c831d8…` 仅重跑横屏顶栏/三档布局、实际 137 字符溢出滚动至完整笔记、竖屏正反面翻面、拿起→编辑器/取消及 UI 原文清理。最终修复按实测顶栏高度预留空间、横屏三档使用紧凑 FlowRow，不把历史全部路径算成最终包重跑。回归阶段 15 张非会话表不变；清理后除个人内容与续读外 14 张表不变，保留 `record` / `although` 两条四覆盖 NULL、笔记为空的重置标记。偏好仅因正常搜索 `although` 改变 `search_history` / `recent_words`；这不是测试前全库/偏好的精确恢复，终态与核验命令见 [§15.9](docs/自测报告.md#159-最终布局回归与终态核验)。仅使用绑定 serial 的专用 AVD，无真机或 Canvas；TalkBack、多指、长内容滚动全部组合、20,000 字符设备边界、强制 I/O 失败、跨设备外来学习事件分叉及全版本升级链未运行，首次启动耗时未量测。

## 一键构建

Windows：

```bat
build-apk.bat
```

macOS / Linux / Git Bash：

```bash
./build-apk.sh
```

或手动执行：

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`，本次交付副本为 `dist/ciyi-1.20.4-dev.apk`（其字节身份见上文「当前交付」与 [自测报告 §57](docs/自测报告.md#57-1204-抽屉分组折叠2026-11-25round-120)；本段是从 1.17.7 起积累的构建入口历史，下面引用的旧哈希只绑定当时那一轮）。1.17.0 的设备验收沿用的是手动 Gradle 门禁 + 独立复制 + 专用模拟器安装（命令与读数见 [自测报告 §18.2](docs/自测报告.md#182-门禁)）；`build-apk.sh` / `build-apk.bat` 在 1.16 收尾时已实跑通过（含 `--rerun-tasks` 全量 76 任务、38 套件 / 421 用例），副本名改为从 `versionName` 派生、脚本不再调用 adb，1.17.1 这一轮就是用该脚本构建并复制副本（76 个任务全部执行、无 `FROM-CACHE` 行，见 [自测报告 §19.3](docs/自测报告.md#193-门禁)），详见 [自测报告 §17](docs/自测报告.md#17-一键构建入口修复与产物不可复现2026-11-17)。重要口径：debug 签名 release 包**不能假定可复现**，同源码重跑历史上得到过不同哈希，因此那一段引用的 `96221e79…` 只绑定 1.17.7 最终构建的字节；重建会覆盖 `dist/` 当前版本副本，重建前请先备份已验收字节包（历史 1.17.6 那轮的备份在 `output/tmp1717/delivered-1.17.6-29060cd6.apk`，不是 1.17.7 的备份记录）。1.17.6 那轮还留了一条重复构建可得相同字节的实测：变异对照还原源码后复跑一键入口，产出的 APK 与验收那趟**字节相同**——说明「不可复现」是「不可依赖」而非「必然不同」，所以产物身份仍然只由拆 APK 数 dex 串的 `APK-STRING` 与设备侧 `pm path` + `sha256sum` 来定，不由「重跑一次看看」来定。另一个口径：带 `-q` 跑该脚本时日志只剩 4 行、不落 gradle 标准输出，所以 1.17.4 那趟的门禁读数不取自日志文本，而是 exit 0 加上「测试 XML 晚于源码、交付副本晚于 XML」的时间戳链（见 [自测报告 §22.5](docs/自测报告.md#225-门禁交付与核验)）；1.17.5 这一趟是不带 `-q` 的完整日志，`BUILD SUCCESSFUL in 1m 40s` 与 `76 actionable tasks: 15 executed, 61 up-to-date` 都在 [output/build-1.17.5.log](output/build-1.17.5.log) 里，时间戳链另行复核过一遍；但同一趟里 `compileReleaseKotlin` 报 `UP-TO-DATE`，日志与时间戳因此都只能证明「产物是这些输入的输出」，证不了「产物带着新串」——那一条由拆 APK 数 dex 串的 `APK-STRING` 补上（见 [自测报告 §24.6](docs/自测报告.md#246-核验脚本自己的缺陷本轮最该留的四条)）。

需要 JDK 17 与 Android SDK（platform 37、build-tools 36.0.0）。`local.properties` 中的 `sdk.dir` 是当前开发机路径，换机后请改成自己的 SDK 目录或设置 `ANDROID_HOME`。

词库包由 `tools/build_banks.mjs` 生成（首次需 `--fetch` 下载 ECDICT 与 Tatoeba 数据），`node tools/validate_banks.mjs` 校验字段、去重、分层与 SHA-256。

## 目录

```
app/src/main/java/com/ciyi/app/
  core/CardFlow.kt         卡片规则：暂存/提交/更正判定、续读状态编解码
  core/Sm2.kt              SM-2 调度与学习步长
  core/Fsrs.kt             FSRS-5 调度（默认参数、三档映射、双语标签）
  core/WordImporter.kt     CSV / JSON / TXT 解析
  core/Apkg.kt             Anki .apkg 解析（新旧 schema、HTML/cloze/发音剥离）
  core/TextDecoding.kt     UTF-8 / GBK 解码回退
  core/Csv.kt              CSV 转义与行拼接（导出用）
  core/SearchText.kt       搜索词归一化与 LIKE 转义
  core/DueForecast.kt      到期预览：按本地日分桶（逾期归今天）
  core/StudyMix.kt         新词∶复习配比：六档刻度、配额分配（最大余数）、复习卡均匀散布
  core/DailyGoal.kt        每日目标与连续天数：业务日分桶、达标/补签格子、额度与 grandfather 口径（纯函数）
  core/Backlog.kt          漏学补偿：30 天窗口欠账、0..4 档刻度到追加量的映射与裁剪、严格模式今日目标（纯函数）
  core/ReminderPolicy.kt   主动提醒的唯一判定处：两级开关、触发时刻与顺延、渠道规格、升级迁移、导入合并（纯函数）
  core/SpellCheck.kt       拼写判定：归一化后精确匹配
  core/BackupReading.kt    备份流式读取、gzip 识别与大小上限
  data/WordRepository.kt   建库、词库包导入、查询、标记（SM-2/FSRS）、算法切换、统计、搜索、难词、CSV、词库包交换、备份恢复、卡片夹
  data/MigrationV2.kt      v1 → v2 纯 SQL 迁移
  data/MigrationV3.kt      v2 → v3：新增 bookmarks 表与索引
  data/MigrationV4.kt      v3 → v4：progress 增加 FSRS 状态列与 SM-2 镜像列
  data/MigrationV5.kt      v4 → v5：多卡片夹与默认夹
  data/MigrationV6.kt      v5 → v6：学习事件、算法元数据、续读、拼写日志
  data/MigrationV7.kt      v6 → v7：撤销栈 undo_stack 表与事件键索引
  data/MigrationV8.kt      v7 → v8：补签表 streak_makeups（只影响打卡展示）
  data/DailyGoalStore.kt   跨词库去重的日词数、分界偏移分桶、补签读写（须在事务内）
  data/LearningJournal.kt  学习事件事务、改判、撤销和后续重放
  data/HistoryStore.kt     学习记录列表查询（按词库/时间窗/关键词/只看改过的，分页）
  data/SpellingState.kt    拼写草稿、尝试身份、重拼和十词小结
  data/SpellingStore.kt    独立尝试日志、候选排序、幂等恢复
  data/ApkgReader.kt       .apkg 的 Android SQLite 适配层
  data/PackExchange.kt     词库包 ZIP 导出与差量导入解析
  data/PackCatalog.kt      词库包清单与行格式
  data/BackupCodec.kt      备份 JSON 编解码与校验（schema 2~9，含卡片夹、学习事件与时长、拼写记录、补签、统计设置、个人内容）
  data/AutoBackup.kt       自动快照
  data/UndoStack.kt        撤销栈：SQLite `undo_stack` 表，与评分提交同事务，含旧 prefs 一次性导入
  data/TtsSpeaker.kt       系统离线发音单例
  data/Reminder.kt         每日提醒：AlarmManager、通知渠道、开机恢复
  data/CiyiWidget.kt       桌面小组件：RemoteViews 渲染与刷新（支持逐卡片配置）
  data/CiyiWidgetConfigureActivity.kt 小组件放置前配置页（词库 / 核心词）
  data/Models.kt           Word / BankInfo / SessionCard / Stats / Settings / ThemeMode 等
  ui/MainViewModel.kt      刷词与拼写会话、设置、统计、搜索、难词、卡片夹、导入/导出状态
  ui/FeedScreen.kt         纵向分页卡片流与顶部/底部栏，横屏双栏布局
  ui/SpellingScreen.kt     主页学习模式分段、字母格拼写、选项和小组小结
  ui/PickupOverlay.kt      长按拿起与主/子扇区
  ui/ExtrasScreens.kt      统计页（含到期预览）、搜索页（含历史/最近查看）、词条详情、难词处理、卡片夹、学习记录
  ui/CiyiDrawer.kt         词库、复习、新词与复习配比、每日上限、提醒、字段开关、发音语速、外观主题、备份与重置
  ui/AppRoot.kt            抽屉、页面切换、文件选择、导入/恢复/重命名弹窗、宽屏限宽
  ui/Theme.kt              浅色/深色双套色板、Material 配色映射、字体层级
  ui/Icons.kt              手绘 Canvas 图标（含星标）
app/src/main/assets/
  packs/manifest.json      词库包清单（版本、词数、核心词数、SHA-256）
  packs/*.tsv              四个内置词库（9 列，含来源）
  packs/licenses/          ECDICT MIT 与 Tatoeba CC-BY 2.0 FR 许可
  banks/*.tsv              1.0 版遗留词库（仅作资源缺失兜底）
  templates/*              导入模板（CSV / JSON / TXT）
app/src/main/res/
  layout/ciyi_widget.xml   小组件布局
  xml/ciyi_widget_info.xml 小组件元数据（尺寸、刷新周期、描述）
  drawable/widget_bg_*.xml 小组件浅色 / 深色背景
app/src/test/              本轮 42 个套件、501 个 JVM/SQLite 用例（不替代设备验收）
docs/                      使用说明、自测报告、运行截图
tools/build_banks.mjs      词库包生成脚本
tools/validate_banks.mjs   词库包校验脚本
dist/ciyi-1.20.4-dev.apk   当前开发包；同目录旧版本副本不代表当前开发版
```

## 文档

- [使用与构建说明](docs/使用与构建说明.md)：环境、构建、安装、交互、导入格式、数据模型、算法参数、数据位置
- [自测报告](docs/自测报告.md)：模拟器验证记录、截图证据、性能读数、已知问题（1.4 报告存档于 [docs/自测报告-v1.4.0.md](docs/自测报告-v1.4.0.md)，1.3 存档于 [docs/自测报告-v1.3.0.md](docs/自测报告-v1.3.0.md)，1.2 存档于 [docs/自测报告-v1.2.0.md](docs/自测报告-v1.2.0.md)，1.1 存档于 [docs/自测报告-v1.1.0.md](docs/自测报告-v1.1.0.md)）
- [更新日志](CHANGELOG.md)

## 数据与许可

词库内容来自两个开放数据集，字段经过整理与筛选：

- **ECDICT**（MIT）：词条、音标、词性、中文释义。https://github.com/skywind3000/ECDICT
- **Tatoeba**（CC-BY 2.0 FR）：英文例句与中文译文。https://tatoeba.org

另有 633 条项目自写词条（例句为原创），作为核心词兜底。完整的许可原文与署名见 `app/src/main/assets/packs/licenses/` 与根目录 `THIRD_PARTY_NOTICES.md`。

音标或例句缺失的扩展词条保留空字段，界面自动隐藏，不编造内容凑数。应用图标、配色、图标线条均为项目内自绘，不依赖付费字体或图标库。
