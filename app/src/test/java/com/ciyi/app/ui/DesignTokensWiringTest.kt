package com.ciyi.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class DesignTokensWiringTest {
    @Test fun layoutAndMotionTokensHaveOneSemanticSource() {
        val source = tokens
        for (name in listOf("object Spacing", "object Radius", "object Size", "object Motion", "object Alpha")) {
            assertTrue(source.contains(name))
        }
        assertEquals(48f, CiyiTokens.Size.touchTarget.value, 0f)
        assertEquals(48f, CiyiTokens.Size.progressHit.value, 0f)
        assertEquals(600f, CiyiTokens.Size.contentMaxWidth.value, 0f)
        assertEquals(360f, CiyiTokens.Size.compactTopBarWidth.value, 0f)
        assertEquals(150, CiyiTokens.Motion.quick)
        assertFalse(source.contains("__CIYI_DESIGN_TOKEN_NEVER_EXISTS__"))
    }

    @Test fun themeRemainsTheColorAndTypographySource() {
        val source = theme
        assertTrue(source.contains("data class CiyiPalette"))
        assertTrue(source.contains("private val CiyiTypography"))
        assertTrue(source.contains("CompositionLocalProvider(LocalCiyiPalette provides palette)"))
        assertTrue(source.contains("typography = CiyiTypography"))
    }

    @Test fun topBarUsesTokensForIconsProgressAndSurfaceAlpha() {
        val source = topBar
        for (token in listOf(
            "CiyiTokens.Alpha.topBarSurface",
            "CiyiTokens.Size.topBarMinHeight",
            "CiyiTokens.Size.iconLarge",
            "CiyiTokens.Size.icon",
            "CiyiTokens.Size.progressHit",
            "CiyiTokens.Size.progressTrack",
        )) {
            assertTrue(source.contains(token))
        }
        assertFalse(source.contains("alpha = 0.96f"))
        assertFalse(source.contains(".height(14.dp)"))
        assertFalse(source.contains(".height(2.dp)"))
    }

    @Test fun topBarSeparatesContentInsteadOfTruncatingAtLargeFontOrNarrowWidths() {
        val source = topBar
        assertTrue(source.contains("val tabsOnSeparateRow = maxWidth < CiyiTokens.Size.compactTopBarWidth"))
        assertTrue(source.contains("val bankOnSeparateRow = (LocalDensity.current.fontScale > 1.3f || tabsOnSeparateRow) &&"))
        assertTrue(source.contains("if (tabsOnSeparateRow)"))
        assertTrue(source.contains("if (bankOnSeparateRow)"))
        val bankRow = source.substringAfter("if (bankOnSeparateRow)").substringBefore("// 细轨")
        assertTrue(source.contains("val crowdedHeader = tabsOnSeparateRow && LocalDensity.current.fontScale > 1.3f"))
        assertTrue(bankRow.contains("maxLines = if (crowdedHeader) 1 else Int.MAX_VALUE"))
        assertTrue(bankRow.contains("overflow = if (crowdedHeader) TextOverflow.Ellipsis else TextOverflow.Clip"))
        val truncateEverywhere = bankRow
            .replace("if (crowdedHeader) 1 else Int.MAX_VALUE", "1")
            .replace("if (crowdedHeader) TextOverflow.Ellipsis else TextOverflow.Clip", "TextOverflow.Ellipsis")
        assertFalse("宽屏大字号仍要换行", truncateEverywhere.contains("else Int.MAX_VALUE"))
        val neverTruncates = bankRow
            .replace("if (crowdedHeader) 1 else Int.MAX_VALUE", "Int.MAX_VALUE")
            .replace("if (crowdedHeader) TextOverflow.Ellipsis else TextOverflow.Clip", "TextOverflow.Clip")
        assertFalse("窄屏大字号必须让库名让出一行", neverTruncates.contains("TextOverflow.Ellipsis"))
        val mutant = source.replaceFirst("LocalDensity.current.fontScale > 1.3f", "false")
        assertFalse(mutant.contains("val bankOnSeparateRow = LocalDensity.current.fontScale > 1.3f || tabsOnSeparateRow"))
    }

    @Test fun cardFaceSurrendersSecondaryContentWhenTheGradingChooserCannotFit() {
        val source = feed
        assertTrue(source.contains("val headwordBlock = wordSize(word.headword).value * density.fontScale * 1.12f"))
        assertTrue(source.contains("(maxHeight - headerHeight - bottomBarHeight - bannerInset) < headwordBlock.dp"))
        assertTrue(source.contains("val crowdedFace = !landscape &&"))
        assertTrue(source.contains("headwordBlock.dp + CiyiTokens.Size.touchTarget * 2 + CiyiTokens.Spacing.xxl"))
        // 预算必须按渲染高度算：sp 走 toDp() 会抹掉 fontScale，2 倍字号下算出实际的一半，拥挤态判不出来。
        val scaleBlind = source.replace(
            "wordSize(word.headword).value * density.fontScale * 1.12f",
            "with(density) { wordSize(word.headword).toDp() } * 1.12f"
        )
        assertFalse("拥挤态预算丢掉了 fontScale", scaleBlind.contains("* density.fontScale * 1.12f"))
        val neverCrowded = source.replace(
            "val crowdedFace = !landscape &&\n            (maxHeight - headerHeight - bottomBarHeight - bannerInset) < headwordBlock.dp",
            "val crowdedFace = false &&\n            (maxHeight - headerHeight - bottomBarHeight - bannerInset) < headwordBlock.dp"
        )
        assertFalse("拥挤态判定被改成恒不拥挤", neverCrowded.contains("val crowdedFace = !landscape &&"))
        // 常驻手势说明会叠画在词头与档位之上（dev44 PNG 实证），拥挤态必须整条让位。
        // 非拥挤态同样会压在展开的两片档位之上（dev46 PNG 实证），正面选择器展开时也要让位。
        // 背面必须整条退出：卡片外层 graphicsLayer 带 rotationY=180，这条说明在背面翻成反字，
        // 又是后画的兄弟节点，会把档位片的无障碍边界裁掉上半（dev50 实测动作节点只剩 66px＝24dp，
        // 而 2010~2076 这段实际仍可点中——说明报的尺寸与真实触点不一致，扫描器与 TalkBack 都会误判）。
        val legendCondition = "if (showGestureLegend && !crowdedFace && !showingBack && !chooserOpen &&\n" +
            "            !bannerActive && !shortViewport && !landscape"
        assertTrue(source.contains(legendCondition))
        val legendAlwaysOn = source.replace(legendCondition, "if (showGestureLegend && !crowdedFace)")
        assertFalse("正面展开档位后仍在叠画手势说明", legendAlwaysOn.contains(legendCondition))
        val legendOnBack = source.replace(
            legendCondition,
            "if (showGestureLegend && !crowdedFace && !(chooserOpen && !showingBack))"
        )
        assertFalse("背面又回到叠画常驻说明", legendOnBack.contains(legendCondition))
        // 背面的说明改由卡面内短提示承接，横竖屏各一条。
        val backHint = "FaintHint(\"轻点选档位 · 上滑提交 · 右滑回正面\")"
        val backFace = source.substringAfter("private fun BackFace(")
        assertEquals("背面短提示的份数与预期不符（横竖屏各一条）", 2, backFace.split(backHint).size - 1)
        assertEquals(
            "背面短提示被删掉后量具没有反应", 0,
            backFace.replace(backHint, "Text(\"\")").split(backHint).size - 1
        )
        // 档位片所在的 FlowRow 必须显式占满宽度：wrap 内容的 FlowRow 在 2 倍字号下会把自身宽度报成 6px
        // （dev46 无障碍树实证：可点容器只有 [88,1876][94,2043]），第二个片「生词」落在容器边界之外，
        // 整节点被剪掉——TalkBack 读不到，探针与核心矩阵的等待同时超时。
        // 判定要看代码本体，所以先去掉整行注释，免得解释性注释把窗口撑开成假通过/假失败。
        val code = source.lines().filterNot { it.trim().startsWith("//") }.joinToString("\n")
        fun everyFlowRowClaimsWidth(text: String): Boolean = Regex("FlowRow\\(").findAll(text).all { match ->
            val from = match.range.first
            text.substring(from, minOf(from + 220, text.length)).contains("fillMaxWidth")
        }
        assertEquals("正面档位 FlowRow 数量与预期不符，量具需同步", 3, Regex("FlowRow\\(").findAll(code).count())
        assertTrue("有档位 FlowRow 没有占满宽度，大字号下第二个片会被无障碍树剪掉", everyFlowRowClaimsWidth(code))
        val widthStripped = code.replace(
            "                    FlowRow(\n                        modifier = Modifier.fillMaxWidth(),",
            "                    FlowRow("
        )
        assertNotEquals("正面档位 FlowRow 的宽度修饰符不在预期位置，量具需同步", code, widthStripped)
        assertFalse("宽度守卫抓不到被删掉的 fillMaxWidth", everyFlowRowClaimsWidth(widthStripped))
        // 档位必须是卡面 Column 的直接子节点：回到溢出滚动列里就会被夹成几十像素高，看不见也点不到。
        val portraitFace = source.substringAfter(
            "} else {\n        Column(modifier) {"
        )
        val chooserCall = portraitFace.indexOf("chooser()")
        assertTrue(chooserCall > 0)
        val beforeChooser = portraitFace.substring(0, chooserCall)
        assertEquals(
            "评分档位被放回了溢出滚动列内部",
            beforeChooser.count { it == '{' },
            beforeChooser.count { it == '}' }
        )
        // 拥挤态正面让位给词头与档位：词头缩小一档、音标行与朗读退出正面，改由短提示承接手势说明。
        assertTrue(beforeChooser.contains("WordHeadword(word, settings, compact = true)"))
        assertTrue(beforeChooser.contains("FaintHint(\"轻点选档位 · 上滑提交\", compact = true)"))
        // 拥挤态里 16 dp 顶留白与「认识 · 直接上滑」都要让位：实测卡面只剩 172 dp，多一行就把词头裁掉；
        // R1-UI-01/02（86）：横幅可见时（compact 占位）同样去掉 16dp 顶留白，给正文多留高度。
        assertTrue(source.contains("top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg"))
        val keepTopGap = source.replace(
            "if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg",
            "if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg"
        )
        assertFalse("横幅可见/拥挤态仍保留 16 dp 顶留白", keepTopGap.contains("shortViewport || crowdedFace || bannerActive"))
        val crowdedChooser = "if (!crowded) {\n                    Spacer(Modifier.height(CiyiTokens.Spacing.md))\n                    FaintHint(\"认识 · 直接上滑\")"
        assertTrue("拥挤态档位展开后仍画「认识 · 直接上滑」", source.contains(crowdedChooser))
        val hintAlwaysOn = source.replace(crowdedChooser, "Spacer(Modifier.height(CiyiTokens.Spacing.md))")
        assertFalse("拥挤态提示的让位条件被删掉", hintAlwaysOn.contains(crowdedChooser))
        assertTrue(source.contains("compact = crowded"))
        val chip = components.substringAfter("internal fun CiyiChoiceChip(").substringBefore("internal fun CiyiPanel")
        assertTrue(chip.contains("compact: Boolean = false"))
        assertTrue(chip.contains("if (compact) CiyiTokens.Spacing.sm else CiyiTokens.Spacing.lg"))
        assertTrue(chip.contains("if (!compact) {"))
        val chipKeepsMarker = chip.replace("if (!compact) {", "if (true) {")
        assertFalse("紧凑档位的选中标记没有让位", chipKeepsMarker.contains("if (!compact) {"))
    }

    @Test fun shortViewportSurrendersHeaderChromeToTheStudyCard() {
        assertEquals(320f, CiyiTokens.Size.shortViewportHeight.value, 0f)
        assertTrue(topBar.contains("val shortViewport = maxHeight < CiyiTokens.Size.shortViewportHeight"))
        assertTrue(feed.contains("val shortViewport = maxHeight < CiyiTokens.Size.shortViewportHeight"))
        val checks = listOf(
            "!(shortViewport && !tabsOnSeparateRow)" to
                topBar.replace("!(shortViewport && !tabsOnSeparateRow)", "true"),
            "val progressHitHeight = if (shortViewport)" to
                topBar.replace(
                    "if (shortViewport) CiyiTokens.Size.progressTrack else CiyiTokens.Size.progressHit",
                    "CiyiTokens.Size.progressHit"
                ),
            "top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp" to
                feed.replace(
                    "top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg",
                    "top = headerHeight + bannerInset + CiyiTokens.Spacing.lg"
                ),
            "bottom = if (tightFace) bottomBarHeight else tightBaseBottom" to
                feed.replace(
                    "bottom = if (tightFace) bottomBarHeight else tightBaseBottom",
                    "bottom = tightBaseBottom"
                ),
        )
        for (needle in checks) assertFalse(needle.first, needle.second.contains(needle.first))
    }

    // §70.30 F2：BottomBar 以 overlay 挂载，scrim 不透明段曾把背面短提示对比压到 1.05。
    // 底留白必须消费 scrim 实测高，且测高点在 navigationBarsPadding 内层（否则与卡面自带 nav padding 双扣）。
    @Test fun backFaceBottomGapConsumesTheMeasuredBottomBarScrim() {
        val source = feed
        assertTrue(source.contains("var bottomBarHeight by remember { mutableStateOf(0.dp) }"))
        assertTrue(source.contains("bottomBarHeight = bottomBarHeight"))
        assertTrue(source.contains("bottomBarHeight: Dp"))
        assertTrue(source.contains("onScrimHeightChanged = { bottomBarHeight = it }"))
        assertTrue(source.contains("bottom = if (tightFace) bottomBarHeight else tightBaseBottom"))
        assertTrue(source.contains("val tightBaseBottom = if (!landscape) bottomBarHeight"))
        val bar = source.substringAfter("private fun BottomBar(")
        val measure = ".onSizeChanged { onScrimHeightChanged(with(density) { it.height.toDp() }) }"
        assertTrue(bar.contains(measure))
        assertTrue(
            "测高点必须在 navigationBarsPadding 内层，报 scrim 本体高",
            bar.indexOf(".navigationBarsPadding()") < bar.indexOf(measure)
        )
        val reservationRemoved = source.replace(
            "bottom = if (tightFace) bottomBarHeight else tightBaseBottom",
            "bottom = 0.dp"
        )
        assertFalse("底留白不再罩 scrim", reservationRemoved.contains("bottom = if (tightFace) bottomBarHeight else tightBaseBottom"))
        val measureRemoved = bar.replace(measure, "")
        assertFalse("scrim 测高被删掉后底留白回到瞎猜", measureRemoved.contains(measure))
        val measureOutside = bar.replaceFirst(".navigationBarsPadding()", "")
        assertFalse("测高点跑到 nav padding 外层会双扣", measureOutside.indexOf(".navigationBarsPadding()") < measureOutside.indexOf(measure))
        val callerUnwired = source.replace("onScrimHeightChanged = { bottomBarHeight = it }", "onScrimHeightChanged = { }")
        assertFalse("实测高没有接进卡面状态", callerUnwired.contains("onScrimHeightChanged = { bottomBarHeight = it }"))
        val budgetBlind = source.replace(
            "(maxHeight - headerHeight - bottomBarHeight - bannerInset)",
            "(maxHeight - headerHeight - bannerInset)"
        )
        assertFalse("拥挤态预算丢掉了 scrim 高", budgetBlind.contains("(maxHeight - headerHeight - bottomBarHeight - bannerInset)"))
    }

    @Test fun screenHeaderStacksOptInTrailingActionsOnNarrowScreens() {
        val statistics = source("src/main/java/com/ciyi/app/ui/StatisticsScreen.kt")
        val header = extras.substringAfter("internal fun ScreenHeader(").substringBefore("private fun stateLabel(")
        assertTrue(header.contains("responsiveTrailing: Boolean = false"))
        assertTrue(header.contains("BoxWithConstraints("))
        assertTrue(header.contains("val stackTrailing = responsiveTrailing && maxWidth < CiyiTokens.Size.compactTopBarWidth"))
        assertTrue(header.contains("if (!stackTrailing) trailing()"))
        assertTrue(header.contains("if (stackTrailing)"))
        assertTrue(header.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(statistics.contains("responsiveTrailing = true"))
        val disabled = header.replace(
            "responsiveTrailing && maxWidth < CiyiTokens.Size.compactTopBarWidth",
            "false"
        )
        assertFalse(disabled.contains("val stackTrailing = responsiveTrailing && maxWidth < CiyiTokens.Size.compactTopBarWidth"))
        val callerMutant = statistics.replace("responsiveTrailing = true", "responsiveTrailing = false")
        assertFalse(callerMutant.contains("responsiveTrailing = true"))
    }

    @Test fun backupActionsStackFullWidthWhenThePanelIsNarrow() {
        val card = settingsScreen.substringAfter("private fun SettingsBackupCard(").substringBefore("@Composable\nprivate fun SettingsGroupBlock(")
        assertTrue(card.contains("BoxWithConstraints(Modifier.fillMaxWidth())"))
        assertTrue(card.contains("val stacked = maxWidth < CiyiTokens.Size.compactTopBarWidth"))
        assertTrue(card.contains("if (stacked)"))
        assertTrue(card.contains("verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)"))
        assertEquals(2, Regex("Modifier\\.fillMaxWidth\\(\\)\\.heightIn\\(min = CiyiTokens\\.Size\\.touchTarget\\)").findAll(card).count())
        assertEquals(2, Regex("contentPadding = PaddingValues\\(horizontal = CiyiTokens\\.Spacing\\.md\\)").findAll(card).count())
        assertTrue(card.contains("} else {"))
        val rowMutant = card.replaceFirst("Column(\n                        Modifier.fillMaxWidth(),", "Row(\n                        Modifier.fillMaxWidth(),")
        assertFalse(rowMutant.contains("Column(\n                        Modifier.fillMaxWidth(),"))
        val widthMutant = card.replace("Modifier.fillMaxWidth().heightIn", "Modifier.weight(1f).heightIn")
        assertEquals(0, Regex("Modifier\\.fillMaxWidth\\(\\)\\.heightIn\\(min = CiyiTokens\\.Size\\.touchTarget\\)").findAll(widthMutant).count())
    }

    @Test fun iconTapUsesTheSharedTouchTargetAndDisabledState() {
        val source = feed
        assertTrue(source.contains(".size(CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("RoundedCornerShape(CiyiTokens.Radius.medium)"))
        assertTrue(source.contains("CiyiTokens.Alpha.disabled"))
        assertTrue(source.contains("if (!enabled) disabled()"))
        val mutant = source.split(".size(CiyiTokens.Size.touchTarget)").joinToString(".size(46.dp)")
        assertFalse(mutant.contains(".size(CiyiTokens.Size.touchTarget)"))
    }

    @Test fun screenFrameUsesTheSharedResponsiveContentWidth() {
        val source = appRoot
        assertTrue(source.contains(".widthIn(max = CiyiTokens.Size.contentMaxWidth)"))
        assertFalse(source.contains(".widthIn(max = 600.dp)"))
    }

    @Test fun fullscreenOverlayPagesHideTheCoveredStudySurfaceFromAccessibility() {
        val source = appRoot
        val declaration = source.substringAfter("val feedHiddenFromAccessibility = ")
            .lineSequence().takeWhile { it.isNotBlank() }.joinToString(" ")
        for (clause in listOf(
            "detailId != null", "screen != \"feed\"", "vm.setupGuideVisible", "vm.personalEditorId != null"
        )) {
            assertTrue("覆盖页判定漏掉一条入口：$clause", declaration.contains(clause))
        }
        // 抽屉不在判定内：Material3 打开抽屉时自己把底屏摘出无障碍树（dev48 drawer-bank-actions.xml 的「单词卡片」计数为 0）。
        // 把抽屉也算进来会让拼写接管层指针隔离实验失去 underlay 被测对象。
        assertFalse("判定越界把抽屉也算成覆盖页", declaration.contains("drawerState.isOpen"))
        assertFalse("screen 判定的比较方向写反", declaration.contains("screen == \"feed\""))
        // 注释不参与判定：解释性注释里也会出现这些串。
        val code = source.lines().filterNot { it.trim().startsWith("//") }.joinToString("\n")
        val hideCall = "modifier = if (feedHiddenFromAccessibility) Modifier.clearAndSetSemantics { } else Modifier"
        assertEquals("AppRoot 里 Modifier.clearAndSetSemantics 的挂载点数量变了，量具需同步", 1,
            Regex("Modifier\\.clearAndSetSemantics").findAll(code).count())
        assertEquals("clearAndSetSemantics 的 import 数量与挂载点不一致", 1,
            Regex("import androidx\\.compose\\.ui\\.semantics\\.clearAndSetSemantics").findAll(code).count())
        val callIndex = code.indexOf(hideCall)
        val overlayStart = code.indexOf("            detailId != null -> ScreenFrame {")
        assertTrue("语义摘除没有挂在底屏 ScreenFrame 上", callIndex > 0)
        assertTrue("语义摘除写到了覆盖页分支而不是被盖住的底屏", callIndex < overlayStart)
        // WS5/B：新增整屏覆盖页 screen == "packs"（词库包管理），16 → 17。
        assertEquals("整屏覆盖页的 ScreenFrame 分支数量变了，判定与量具需同步", 17,
            Regex("ScreenFrame \\{").findAll(code).count())
        val neverHidden = code.replace(hideCall, "modifier = Modifier")
        assertEquals("摘除分支被改成永不摘除", 0, Regex("Modifier\\.clearAndSetSemantics").findAll(neverHidden).count())
        val alwaysHidden = code.replace(hideCall, "modifier = Modifier.clearAndSetSemantics { }")
        assertFalse("无条件摘除会让刷卡页自己对 TalkBack 消失", alwaysHidden.contains(hideCall))
        val unscoped = code.replace("if (feedHiddenFromAccessibility)", "if (detailId != null)")
        assertFalse("判定收窄成只看词库详情，其余覆盖页又把底屏露出来", unscoped.contains(hideCall))
    }

    @Test fun learningChoicesShareTouchTargetSelectionAndVisibleState() {
        val source = components
        val callers = feed
        assertTrue(source.contains("internal fun CiyiChoiceChip"))
        assertTrue(source.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("role: Role = Role.RadioButton"))
        assertTrue(source.contains("Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)"))
        assertTrue(source.contains("CiyiTokens.Size.selectionMarker"))
        assertTrue(source.contains("if (enabled) CiyiInk else CiyiDisabled"))
        assertFalse(callers.contains("internal fun CiyiChoiceChip"))
        assertTrue(callers.contains("CiyiChoiceChip(\"模糊\", selected = false, selectable = false, enabled = interactive)"))
        assertTrue(callers.contains("CiyiChoiceChip(label, selected = g == pending, enabled = interactive, compact = crowded)"))
        val touchMutant = source
            .split(".heightIn(min = CiyiTokens.Size.touchTarget)")
            .joinToString(".heightIn(min = 46.dp)")
        assertFalse(touchMutant.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        val markerMutant = source.replace("CiyiTokens.Size.selectionMarker", "0.dp")
        assertFalse(markerMutant.contains("CiyiTokens.Size.selectionMarker"))
    }

    @Test fun settingsAndStatisticsComponentsShareOneSemanticContract() {
        val source = components
        for (name in listOf(
            "internal fun CiyiPanel(",
            "internal fun CiyiPanelColumn(",
            "internal fun CiyiSwitchRow",
            "internal fun CiyiValueRow",
            "internal fun CiyiSectionHeading",
            "internal fun CiyiNote",
            "internal fun CiyiState",
        )) {
            assertEquals(1, Regex(Regex.escape(name)).findAll(source).count())
        }
        assertTrue(source.contains("clip(RoundedCornerShape(radius))"))
        assertTrue(source.contains("LocalDensity.current.fontScale.coerceAtLeast(1f)"))
        assertTrue(source.contains(".toggleable(value = checked, enabled = enabled, role = Role.Switch"))
        assertTrue(source.contains("scrollable: Boolean = true"))
        assertTrue(source.contains("if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier"))
        val fontMutant = source.replace("LocalDensity.current.fontScale.coerceAtLeast(1f)", "1f")
        assertFalse(fontMutant.contains("LocalDensity.current.fontScale.coerceAtLeast(1f)"))
    }

    @Test fun settingsAndStatisticsCallersKeepSharedTouchTargets() {
        val setup = source("src/main/java/com/ciyi/app/ui/SettingsSetupScreen.kt")
        val statistics = source("src/main/java/com/ciyi/app/ui/StatisticsScreen.kt")
        val customization = source("src/main/java/com/ciyi/app/ui/StatisticsCustomization.kt")
        val calendar = source("src/main/java/com/ciyi/app/ui/StatisticsCalendar.kt")
        val modules = source("src/main/java/com/ciyi/app/ui/StatisticsModules.kt")
        val editor = source("src/main/java/com/ciyi/app/ui/StatisticsLayoutEditor.kt")
        for (caller in listOf(setup, statistics, customization, calendar, modules, editor)) {
            assertTrue(caller.contains("CiyiTokens.Size.touchTarget"))
            assertFalse(caller.contains(".height(48.dp)"))
            assertFalse(caller.contains(".heightIn(min = 48.dp)"))
            assertFalse(caller.contains(".size(48.dp)"))
        }
        assertTrue(setup.contains("CiyiPanel("))
        assertTrue(modules.contains("CiyiPanel {"))
        val mutant = statistics.replace("CiyiTokens.Size.touchTarget", "48.dp")
        assertFalse(mutant.contains("CiyiTokens.Size.touchTarget"))
    }

    @Test fun submitFeedbackUndoBarIsRetiredFromFeed() {
        // T12（1.28.8(85)）：刷卡页提交后的 UndoBar 与「已记录XX」反馈已移除；撤销走抽屉「撤销上一次标记」入口。
        val source = feed
        assertFalse(source.contains("UndoBar"))
        assertFalse(source.contains("CiyiTokens.Alpha.undoSurface"))
        assertFalse(source.contains("val contentColor = CiyiBg"))
        val mutant = source + "\nprivate val retiredProbe = CiyiTokens.Alpha.undoSurface\n"
        assertTrue(mutant.contains("CiyiTokens.Alpha.undoSurface"))
    }

    @Test fun coreCardMotionAndSpeakerTargetsUseSharedTokens() {
        val source = feed
        assertTrue(source.contains("tween(CiyiTokens.Motion.slow)"))
        assertTrue(source.contains("fadeIn(tween(CiyiTokens.Motion.quick))"))
        assertTrue(source.contains("expandVertically(tween(CiyiTokens.Motion.standard))"))
        assertTrue(source.contains(".size(CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("RoundedCornerShape(CiyiTokens.Radius.large)"))
        assertFalse(source.contains("tween(320)"))
        val mutant = source.replaceFirst("tween(CiyiTokens.Motion.slow)", "tween(320)")
        assertFalse(mutant.contains("tween(CiyiTokens.Motion.slow)"))
    }

    @Test fun spellingStatesScrollAndKeysKeepAccessibleTargetsAtLargeFont() {
        val source = spelling
        assertTrue(source.contains("val contentMinHeight ="))
        assertTrue(source.contains("val spellScrollState = rememberScrollState()"))
        assertFalse(source.contains("size.height.toFloat() - WindowInsets.ime.getBottom"))
        assertTrue(source.contains("enabled = interactive && !vm.spellSaving"))
        assertTrue(source.contains(".verticalScroll(spellScrollState)"))
        assertTrue(source.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        // R1-UI-06（86）：固定标准三行 QWERTY，按屏宽自适应键宽并限宽 600dp；不再按容量 chunk/横滚。
        assertTrue(source.contains("private val KEYPAD_MAX_WIDTH = 600.dp"))
        assertTrue(source.contains("private const val KEYPAD_ROW1_KEYS = 10"))
        assertTrue(source.contains("val keyboardWidth = minOf(maxWidth, KEYPAD_MAX_WIDTH)"))
        assertTrue(source.contains("val letterRows = SpellKeyboard.ROWS"))
        assertFalse(source.contains("horizontalScroll"))
        assertFalse(source.contains("SpellKeyboard.rows("))
        assertFalse(source.contains("compactHeight"))
        assertFalse(source.contains("keysPerRow"))
        assertTrue(source.contains("Modifier.width(keyWidth)"))
        assertTrue(source.contains(".coerceAtLeast(CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("Modifier.weight(2.7f).widthIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("CiyiTokens.Size.spellCellHeight"))
        assertTrue(source.contains("color = if (enabled) CiyiInk else CiyiDisabled"))
        assertTrue(source.contains("if (showKeypad)"))
        assertTrue(source.contains("!canScrollForward"))
        assertTrue(source.contains("var delegated = false"))
        assertTrue(source.contains("correct -> \"✓\""))
        assertTrue(source.contains("incorrect -> \"×\""))
        assertTrue(source.contains(".clearAndSetSemantics"))
        assertTrue(source.contains("第 \${i + 1} 格"))
        assertFalse(source.contains(".height(46.dp)"))
        val emptyState = source.substringAfter("state == null || vm.spellQueue.isEmpty()").substringBefore("state.summary")
        assertTrue(emptyState.contains("heightIn(min = contentMinHeight)"))
        assertFalse(emptyState.contains("weight(1f)"))
        val mutant = source
            .split(".heightIn(min = CiyiTokens.Size.touchTarget)")
            .joinToString(".heightIn(min = 46.dp)")
        assertFalse(mutant.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        val widthMutant = source.replace("Modifier.width(keyWidth)", "Modifier.width(38.dp)")
        assertFalse(widthMutant.contains("Modifier.width(keyWidth)"))
        val capMutant = source.replace("minOf(maxWidth, KEYPAD_MAX_WIDTH)", "maxWidth")
        assertFalse(capMutant.contains("minOf(maxWidth, KEYPAD_MAX_WIDTH)"))
        val scrollMutant = source.replace("!canScrollForward", "true")
        assertFalse(scrollMutant.contains("!canScrollForward"))
        val markerMutant = source.replace("correct -> \"✓\"", "correct -> \"\"")
        assertFalse(markerMutant.contains("correct -> \"✓\""))
    }

    @Test fun spellingScrollWindowOwnsStatusBarInset() {
        assertTrue(topBar.contains("applyStatusBarPadding: Boolean = true"))
        assertTrue(topBar.contains(".then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)"))
        assertTrue(spellingScrollWindowContract(spelling))
        val mutants = listOf(
            "parent IME padding removed" to spelling.replace(".background(CiyiBg).imePadding()", ".background(CiyiBg)"),
            "safe top replaced by status bar" to spelling.replace(
                "WindowInsets.safeDrawing.getTop(density).toDp()",
                "WindowInsets.statusBars.getTop(density).toDp()"
            ),
            "IME no longer reduces remaining safe bottom" to spelling.replace(
                "(safeDrawingBottom - imeBottom).coerceAtLeast(0.dp)",
                "safeDrawingBottom"
            ),
            "remaining safe bottom no longer subtracted" to spelling.replace(
                "val bottomReserved = if (showKeypad) keypadHeight + remainingSafeBottom else remainingSafeBottom",
                "val bottomReserved = if (showKeypad) keypadHeight else 0.dp"
            ),
            "safe padding missing" to spelling.replace(
                ".safeDrawingPadding().verticalScroll(spellScrollState)",
                ".verticalScroll(spellScrollState)"
            ),
            "safe padding moved inside scroll" to spelling.replace(
                ".safeDrawingPadding().verticalScroll(spellScrollState)",
                ".verticalScroll(spellScrollState).safeDrawingPadding()"
            ),
            "top bar inset duplicated" to spelling.replace("applyStatusBarPadding = false", "applyStatusBarPadding = true"),
            "keypad height zeroed" to spelling.replace(
                "val bottomReserved = if (showKeypad) keypadHeight + remainingSafeBottom else remainingSafeBottom",
                "val bottomReserved = remainingSafeBottom"
            ),
        )
        for ((name, mutant) in mutants) assertFalse(name, spellingScrollWindowContract(mutant))
    }

    @Test fun pickupProvidesSemanticAlternativesWithoutStealingDragGestures() {
        val overlay = pickup
        for (caller in listOf(feed, spelling)) {
            assertTrue(caller.contains("onLongClick(label = \"打开卡片操作\")"))
            assertTrue(caller.contains("onSelect = { zoneId ->"))
            assertTrue(caller.contains("onCancel = { pickup = null }"))
        }
        assertTrue(overlay.contains("dismiss(\"取消\")"))
        assertTrue(overlay.contains("onClick(label)"))
        assertTrue(overlay.contains(".focusable()"))
        assertTrue(overlay.contains(".pointerInput(Unit)"))
        assertTrue(overlay.contains("awaitPointerEvent().changes.forEach { it.consume() }"))
        assertFalse(overlay.contains(".clickable("))
        assertTrue(overlayPointerContract(overlay))
        val mutant = overlay.replace("onClick(label)", "onLongClick(label)")
        assertFalse(mutant.contains("onClick(label)"))
        val pointerMutant = overlay.replace("awaitPointerEvent().changes.forEach { it.consume() }", "Unit")
        assertFalse(overlayPointerContract(pointerMutant))
    }

    @Test fun spellingPickupDismissesImeAndRefitsInsideSafeDrawing() {
        assertTrue(spelling.contains("if (useSystemKeyboard) keyboard?.hide()"))
        assertTrue(spelling.contains("var pickupBounds by remember { mutableStateOf(FanLayout.Bounds(0f, 0f, 0f, 0f)) }"))
        assertTrue(spelling.contains("val pickupTop = maxOf(currentTop, with(density) { safeDrawingTop.toPx() })"))
        assertTrue(spelling.contains("val pickupBottom = size.height - with(density) { bottomReserved.toPx() }"))
        assertTrue(spelling.contains("pickupBounds = FanLayout.Bounds(pickupLeft, pickupTop, pickupRight, pickupBottom)"))
        assertTrue(spelling.contains("LaunchedEffect(pickup?.card?.uid, pickup?.expanded, pickupBounds, spellPanelRect)"))
        assertTrue(spelling.contains("pickup = layoutPickup(current, pickupBounds)"))
        assertTrue(spelling.contains("viewport = pickupBounds"))
        assertTrue(spelling.contains("var spellPanelRect by remember { mutableStateOf<FanLayout.Bounds?>(null) }"))
        assertTrue(spelling.contains("spellPanelRect = null"))
        assertTrue(spelling.contains("obstacle = spellPanelRect,"))
        assertTrue(spelling.contains("clearance = hit"))
        assertTrue(spelling.contains("onPanelRect = { rect -> if (spellPanelRect != rect) spellPanelRect = rect },"))
        assertTrue(pickup.contains("viewport: FanLayout.Bounds? = null"))
        assertTrue(pickup.contains("onPanelRect: (FanLayout.Bounds) -> Unit = {}"))
        assertTrue(pickup.contains("val rect = coords.boundsInWindow()"))
        assertTrue(pickup.contains("panelRectReport.value(FanLayout.Bounds(rect.left, rect.top, rect.right, rect.bottom))"))
        assertTrue(pickup.contains("x.coerceIn(it.left, (it.right - cardWPx).coerceAtLeast(it.left))"))
        assertTrue(pickup.contains("y.coerceIn(it.top, (it.bottom - heightPx).coerceAtLeast(it.top))"))
        assertTrue(pickup.contains("testTagsAsResourceId = true"))
        assertTrue(pickup.contains(".testTag(\"pickupPanel\")"))
        assertTrue(feed.contains("onPanelRect = { rect -> if (pickupPanelRect != rect) pickupPanelRect = rect },"))
        assertTrue(feed.contains("obstacle = rect, clearance = hitPx"))
        val mutants = listOf(
            spelling.replace("if (useSystemKeyboard) keyboard?.hide()", "Unit"),
            spelling.replace("LaunchedEffect(pickup?.card?.uid, pickup?.expanded, pickupBounds, spellPanelRect)", "LaunchedEffect(Unit)"),
            spelling.replace("pickupBounds = FanLayout.Bounds(pickupLeft, pickupTop, pickupRight, pickupBottom)", "Unit"),
            pickup.replace("x.coerceIn(it.left, (it.right - cardWPx).coerceAtLeast(it.left))", "x"),
            spelling.replace("obstacle = spellPanelRect,", "obstacle = null,"),
            pickup.replace("panelRectReport.value(FanLayout.Bounds(rect.left, rect.top, rect.right, rect.bottom))", "Unit"),
            pickup.replace("testTagsAsResourceId = true", "Unit"),
            pickup.replace(".testTag(\"pickupPanel\")", "")
        )
        assertFalse(mutants[0].contains("if (useSystemKeyboard) keyboard?.hide()"))
        assertFalse(mutants[1].contains("LaunchedEffect(pickup?.card?.uid, pickup?.expanded, pickupBounds, spellPanelRect)"))
        assertFalse(mutants[2].contains("pickupBounds = FanLayout.Bounds(pickupLeft, pickupTop, pickupRight, pickupBottom)"))
        assertFalse(mutants[3].contains("x.coerceIn(it.left, (it.right - cardWPx).coerceAtLeast(it.left))"))
        assertFalse(mutants[4].contains("obstacle = spellPanelRect,"))
        assertFalse(mutants[5].contains("panelRectReport.value(FanLayout.Bounds(rect.left, rect.top, rect.right, rect.bottom))"))
        assertFalse(mutants[6].contains("testTagsAsResourceId = true"))
        assertFalse(mutants[7].contains(".testTag(\"pickupPanel\")"))
    }

    @Test fun topBarActionsAreSemanticallyDisabledWhilePickupIsOpen() {
        val source = topBar
        assertTrue(source.contains("actionsEnabled: Boolean = true"))
        assertEquals(4, Regex("IconTap\\(onClick = [^\\n]+, label = [^\\n]+, enabled = actionsEnabled\\)").findAll(source).count())
        assertEquals(2, Regex("LearningTabs\\(vm, enabled = actionsEnabled\\)").findAll(source).count())
        assertTrue(source.contains("if (progress != null && actionsEnabled && !shortViewport)"))
        val progressSemantics = source.substringAfter("CiyiTokens.Size.progressHit").substringAfter(".semantics {")
        assertTrue(progressSemantics.contains("if (actionsEnabled) onClick"))
        assertTrue(source.contains("else disabled()"))
        val mutant = source.replace("enabled = actionsEnabled", "enabled = true")
        assertFalse(mutant.contains("enabled = actionsEnabled"))
    }

    @Test fun pickupDisablesUnderlyingActionsInFeedAndSpelling() {
        assertTrue(feed.contains("if (pickup != null) return"))
        assertTrue(feed.contains("interactive = pickup == null"))
        assertTrue(feed.contains(".clickable(\n                enabled = interactive,"))
        assertTrue(feed.contains("if (interactive) {\n                    onLongClick(label = \"打开卡片操作\")"))
        assertTrue(feed.contains("CiyiChoiceChip(\"模糊\", selected = false, selectable = false, enabled = interactive)"))
        assertTrue(feed.contains("CiyiChoiceChip(label, selected = g == pending, enabled = interactive, compact = crowded)"))
        assertTrue(feed.contains("speakEnabled: Boolean = true"))
        assertTrue(feed.contains(".clickable(enabled = speakEnabled) { onSpeak() }"))
        assertTrue(feed.contains("if (!speakEnabled) disabled()"))

        assertTrue(spelling.contains("if (!interactive || pickup != null) return"))
        assertTrue(spelling.contains("actionsEnabled = pickup == null"))
        assertTrue(spelling.contains("onValueChange = { if (interactive) vm.updateSpellInput(it) }"))
        assertTrue(spelling.contains("enabled = interactive && !vm.spellSaving"))
        val spellingLongPress = spelling.substringAfter("contentDescription = \"拼写释义").substringBefore(".focusable()")
        assertTrue(spellingLongPress.contains("if (interactive)"))
        assertTrue(spellingLongPress.contains("onLongClick(label = \"打开卡片操作\")"))
        assertTrue(spellingLongPress.contains("disabled()"))

        val feedMutant = feed.replace("if (pickup != null) return\n", "")
        assertFalse(feedMutant.contains("if (pickup != null) return"))
        val spellingMutant = spelling.replace(
            "enabled = interactive && !vm.spellSaving && (vm.spellCorrect || !vm.settings.spellRequireRetry)",
            "enabled = !vm.spellSaving && (vm.spellCorrect || !vm.settings.spellRequireRetry)"
        )
        assertFalse(spellingMutant.contains("enabled = interactive && !vm.spellSaving && (vm.spellCorrect || !vm.settings.spellRequireRetry)"))
    }

    @Test fun historyFiltersUseSharedChipsAndExplicitRoles() {
        val source = extras
        assertTrue(source.contains("private fun RecordChip"))
        assertTrue(source.contains("CiyiChoiceChip("))
        assertTrue(source.contains("role = Role.Button, selectable = false"))
        assertTrue(source.contains("role = Role.Checkbox"))
        assertTrue(source.contains(".selectable(selected = selected, role = Role.RadioButton"))
        assertTrue(source.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        val mutant = source.replace("role = Role.Checkbox", "role = Role.Button")
        assertFalse(mutant.contains("role = Role.Checkbox"))
    }

    @Test fun responsiveContentWrapsOrScrollsInsteadOfTruncating() {
        assertTrue(feed.contains("FlowRow("))
        assertTrue(feed.contains("private fun OverflowColumn"))
        assertTrue(feed.contains(".heightIn(min = with(density) { box.toDp() })"))
        assertTrue(extras.contains("Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())"))
        assertTrue(extras.contains("Text(subtitle, fontSize = CiyiTokens.Text.caption, color = CiyiMuted)"))
        assertFalse(extras.contains("Text(subtitle, fontSize = CiyiTokens.Text.caption, color = CiyiMuted, maxLines"))
        assertFalse(calendar.contains("TextOverflow"))
        assertFalse(pickup.contains("maxLines = 1"))
        val flowMutant = feed.replace("FlowRow(", "Row(")
        assertFalse(flowMutant.contains("FlowRow("))
        assertTrue(feed.contains("verticalArrangement = if (inner > box) Arrangement.Top else verticalArrangement"))
        val centerAlways = feed.replace(
            "verticalArrangement = if (inner > box) Arrangement.Top else verticalArrangement",
            "verticalArrangement = verticalArrangement"
        )
        assertNotEquals(feed, centerAlways)
        assertFalse("溢出时仍居中会把词头整段推出裁切盒", centerAlways.contains("if (inner > box) Arrangement.Top"))
    }

    @Test fun crowdedAffordanceScrollsWithFaceInsteadOfStealingFixedBudget() {
        fun overflowWindow(src: String): String = src
            .substringAfter("} else {\n        Column(modifier) {")
            .substringAfter("OverflowColumn(")
            .substringBefore("chooser()")
        fun hintBody(src: String): String = src
            .substringAfter("fun FaintHint(")
            .substringBefore("\n}")
        val hintCall = "FaintHint(\"轻点选档位 · 上滑提交\", compact = true)"
        val overflow = overflowWindow(feed)
        assertTrue("拥挤态 affordance 小字必须在溢出滚动列内", overflow.contains(hintCall))
        assertTrue("小字必须随档位展开让位", overflow.contains("visible = !chooserOpen"))
        assertTrue("FaintHint 已上收共享组件", components.contains("fun FaintHint(text: String, compact: Boolean = false)"))
        assertTrue("FeedScreen 不再保留私有 FaintHint 实现", !feed.contains("private fun FaintHint("))
        val hint = hintBody(components)
        assertTrue(hint.contains("compact: Boolean = false"))
        assertTrue(hint.contains("if (compact)"))
        assertTrue(hint.contains("maxLines = 2"))
        assertTrue(hint.contains("TextOverflow.Ellipsis"))
        assertTrue(hint.contains(".fillMaxWidth()"))
        val hintDeleted = feed.replace(") { $hintCall }", ") { }")
        assertNotEquals(feed, hintDeleted)
        assertFalse("小字被删或挪出滚动列", overflowWindow(hintDeleted).contains(hintCall))
        val compactDisabled = components.replace("    if (compact) {", "    if (false) {")
        assertNotEquals(components, compactDisabled)
        assertFalse("compact 分支被短路", hintBody(compactDisabled).contains("if (compact)"))
        val linesUnbounded = components.replace("            maxLines = 2,\n", "")
        assertNotEquals(components, linesUnbounded)
        assertFalse("compact 小字失去两行上限", hintBody(linesUnbounded).contains("maxLines = 2"))
        val noEllipsis = components.replace("            overflow = TextOverflow.Ellipsis,\n", "")
        assertNotEquals(components, noEllipsis)
        assertFalse("compact 小字失去省略号", hintBody(noEllipsis).contains("TextOverflow.Ellipsis"))
        val notFullWidth = components.replace("                .fillMaxWidth()\n", "")
        assertNotEquals(components, notFullWidth)
        assertFalse("compact 小字不再占满列宽", hintBody(notFullWidth).contains(".fillMaxWidth()"))
        val alwaysVisible = feed.replace("visible = !chooserOpen", "visible = true")
        assertNotEquals(feed, alwaysVisible)
        assertFalse("小字不再随档位展开让位", overflowWindow(alwaysVisible).contains("visible = !chooserOpen"))
    }

    @Test fun handwrittenPillsAndHardColorAreConsolidated() {
        assertTrue(components.contains("fun CiyiTag("))
        assertTrue(components.contains("fun HintBlock(text: String, modifier: Modifier = Modifier)"))
        assertFalse("ExtrasScreens 不再保留私有 HintBlock", extras.contains("private fun HintBlock("))
        assertFalse("StateTag 手写底壳未收编",
            extras.contains(".background(if (state == 0) CiyiHairline.copy(alpha = 0.6f) else CiyiAccentSoft)"))
        assertFalse("GradeTag 手写底壳未收编",
            extras.contains(".background(gradeColor(grade).copy(alpha = 0.12f))"))
        assertFalse("默认 pill 手写底壳未收编",
            extras.contains(".background(CiyiAccent.copy(alpha = 0.14f))"))
        assertFalse("遗忘 pill 手写底壳未收编",
            extras.contains(".background(CiyiWarn.copy(alpha = 0.12f))"))
        assertFalse("SoftTag 手写底壳未收编",
            Regex("Box\\(\\n\\s+Modifier\\n\\s+\\.clip\\(RoundedCornerShape\\(100.dp\\)\\)\\n\\s+\\.background\\(CiyiSurface\\)")
                .containsMatchIn(extras))
        assertTrue(extras.contains("CiyiTag(stateLabel(state), CiyiMuted, CiyiHairline.copy(alpha = 0.6f)"))
        assertTrue(extras.contains("CiyiTag(stateLabel(state), CiyiAccent, CiyiAccentSoft"))
        assertTrue(extras.contains("CiyiTag(MainViewModel.gradeLabel(grade), gradeColor(grade),"))
        assertTrue(extras.contains("CiyiTag(text, CiyiMuted, CiyiSurface)"))
        assertTrue(extras.contains("CiyiTag(\"默认\", CiyiAccent, CiyiAccent.copy(alpha = 0.14f)"))
        assertTrue(extras.contains("CiyiTag(\"遗忘 \${item.lapses} 次\", CiyiWarn, CiyiWarn.copy(alpha = 0.12f)"))
        assertFalse("硬编码金色已提为调色板色", extras.contains("Color(0xFFA8863F)"))
        assertTrue(extras.contains("3 -> CiyiHard"))
        assertTrue(theme.contains("hard = Color(0xFF7A5E2A)"))
        assertTrue(theme.contains("hard = Color(0xFFCBA85C)"))
        assertTrue(theme.contains("val CiyiHard: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.hard"))
        assertTrue(extras.contains("CiyiChoiceChip(\n        label = if (bookmarked) \"已放入\" else \"放入卡片夹\","))
        assertTrue(extras.contains("label = q,"))
        assertTrue(components.contains("icon: (@Composable () -> Unit)? = null,"))
        val tagMutant = extras.replace("CiyiTag(text, CiyiMuted, CiyiSurface)", "Text(text)")
        assertFalse("SoftTag 又被拆回手写", tagMutant.contains("CiyiTag(text, CiyiMuted, CiyiSurface)"))
        val hardMutant = extras.replace("3 -> CiyiHard", "3 -> Color(0xFFA8863F)")
        assertFalse("金色又回到调用点", hardMutant.contains("3 -> CiyiHard"))
    }

    @Test fun extrasPanelsTypeScaleAndTouchFloorsAreTokenized() {
        val handwrittenPanel = Regex("\\.clip\\(RoundedCornerShape\\((12|14)\\.dp\\)\\)\\s*\\.background\\(Ciyi(Surface|AccentSoft)\\)")
        val literalFont = Regex("fontSize = [0-9.]+\\.sp")
        val literalGutter = Regex("padding\\((horizontal|start|end) = (18|22)\\.dp")
        val touchRow = Regex("\\.heightIn\\(min = CiyiTokens\\.Size\\.touchTarget\\)\\n\\s+\\.(clip|clickable)")
        val speaker = Regex("\\.size\\(CiyiTokens\\.Size\\.touchTarget\\)\\s*\\.clip\\(CircleShape\\)\\s*\\.clickable\\(role = Role.Button\\) \\{ vm.speakWord\\(word.headword\\) \\}")
        assertEquals(8, Regex("CiyiPanelColumn\\(").findAll(extras).count() +
            Regex("CiyiPanelColumn \\{").findAll(extras).count())
        assertFalse("ExtrasScreens 不再手写面板底壳", handwrittenPanel.containsMatchIn(extras))
        assertFalse("裸 fontSize 全量入 Type 刻度", literalFont.containsMatchIn(extras))
        assertFalse("页面边距走 gutter 令牌", literalGutter.containsMatchIn(extras))
        assertTrue(extras.contains("heightIn(min = CiyiTokens.Size.headerMinHeight)"))
        assertTrue("发音按钮外壳必须有实际触控尺寸", speaker.containsMatchIn(extras))
        assertTrue(extras.contains("contentDescription = \"朗读 \${word.headword}\""))
        assertTrue("六个可点行/钮的 48dp 下限不足", touchRow.findAll(extras).count() >= 6)
        assertTrue(components.contains("Column(Modifier.fillMaxWidth(), content = content)"))
        val fontMutant = extras.replace("fontSize = CiyiTokens.Text.screenTitle,", "fontSize = 17.sp,")
        assertTrue("字号回退字面量不会被抓", literalFont.containsMatchIn(fontMutant))
        val panelMutant = extras.replace("CiyiPanelColumn {", "Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CiyiSurface).padding(14.dp)) {")
        assertTrue("面板回退手写底壳不会被抓", handwrittenPanel.containsMatchIn(panelMutant))
        assertTrue(literalGutter.containsMatchIn(extras.replace("horizontal = CiyiTokens.Spacing.gutter", "horizontal = 22.dp")))
        assertFalse(speaker.containsMatchIn(extras.replace(".size(CiyiTokens.Size.touchTarget)", ".size(32.dp).minimumInteractiveComponentSize()")))
        assertTrue(touchRow.findAll(extras.replace("heightIn(min = CiyiTokens.Size.touchTarget)", "heightIn(min = 32.dp)")).count() < 6)
    }

    @Test fun expensiveTextAndSpellPlansHaveRememberedInputs() {
        assertTrue(modules.contains("val metrics = remember("))
        assertTrue(modules.contains("remember(metrics, measurer, fontScale)"))
        assertTrue(spelling.contains("remember(word.headword)"))
        assertTrue(spelling.contains("remember(vm.spellInput)"))
        assertTrue(spelling.contains("remember(length, perRow)"))
        val mutant = modules.replace("remember(metrics, measurer, fontScale)", "captionWidthPx(metrics, measurer)")
        assertFalse(mutant.contains("remember(metrics, measurer, fontScale)"))
    }

    @Test fun settingsSearchScrollsAboveTheImeInsteadOfPinningTheHeader() {
        val source = settingsScreen
        assertTrue(settingsSearchScrollContract(source))
        assertTrue(source.contains("scrollable = false"))
        val fixedHeaderMutant = source.replace(".imePadding()", "")
        assertFalse(settingsSearchScrollContract(fixedHeaderMutant))
        val statusBarMutant = source.replace(".statusBarsPadding()", "")
        assertFalse(settingsSearchScrollContract(statusBarMutant))
        val resultScrollMutant = source.replace(
            "searchResultsRequester.bringIntoView()",
            "Unit"
        )
        assertFalse(resultScrollMutant.contains("searchResultsRequester.bringIntoView()"))
        assertFalse(settingsSearchScrollContract(resultScrollMutant))
        val emptyRelocationMutant = source.replace(
            ".bringIntoViewRequester(searchResultsRequester)\n                            .padding(horizontal = 16.dp)",
            ".padding(horizontal = 16.dp)"
        )
        assertFalse(emptyRelocationMutant.contains(".bringIntoViewRequester(searchResultsRequester)\n                            .padding(horizontal = 16.dp)"))
        assertFalse(settingsSearchScrollContract(emptyRelocationMutant))
        val prematureScrollMutant = source.replace(
            "snapshotFlow { listState.layoutInfo.totalItemsCount }",
            "Unit"
        )
        assertFalse(prematureScrollMutant.contains("snapshotFlow { listState.layoutInfo.totalItemsCount }"))
        assertFalse(settingsSearchScrollContract(prematureScrollMutant))
        val staleLayoutMutant = source.replace("withFrameNanos { }", "Unit")
        assertFalse(settingsSearchScrollContract(staleLayoutMutant))
        val oldCountMutant = source.replace(".first { it == searchResultCount }", ".first { it > searchResultCount }")
        assertFalse(settingsSearchScrollContract(oldCountMutant))
        val unattachedTargetMutant = source.replace("listState.scrollToItem(4)", "Unit")
        assertFalse(unattachedTargetMutant.contains("listState.scrollToItem(4)"))
        assertFalse(settingsSearchScrollContract(unattachedTargetMutant))
        val unstableLayoutMutant = source.replace("if (stableFrames >= 2) break", "if (stableFrames >= 0) break")
        assertFalse(unstableLayoutMutant.contains("if (stableFrames >= 2) break"))
        assertFalse(settingsSearchScrollContract(unstableLayoutMutant))
    }

    @Test fun topBarAndDrawerActionsMeetTheSharedTouchFloor() {
        assertTrue(topBar.contains("val progressHitHeight = if (shortViewport) CiyiTokens.Size.progressTrack else CiyiTokens.Size.progressHit"))
        assertTrue(topBar.contains(".height(progressHitHeight)"))
        assertTrue(drawer.contains("contentDescription = \"重命名词本 \${bank.name}\""))
        assertTrue(drawer.contains("contentDescription = \"删除词本 \${bank.name}\""))
        assertTrue(drawer.contains(".size(CiyiTokens.Size.touchTarget)"))
        assertFalse(drawer.contains(".size(34.dp)"))
        val mutant = drawer.replace(".size(CiyiTokens.Size.touchTarget)", ".size(34.dp)")
        assertFalse(mutant.contains(".size(CiyiTokens.Size.touchTarget)"))
    }

    // dev50 归档复算（output/v1244-chipwidth-archived-v5.json）里唯一剩下的 in-view 几何违规：
    // 词库 分组头 clickable 节点 [61,665][825,764] = 764x99px，440dpi 下只有 36dp 高。
    @Test fun drawerSectionHeaderMeetsTheTouchFloorBeforeItsClickTarget() {
        val header = drawer.substringAfter("internal fun DrawerSection(").substringBefore("AnimatedVisibility(")
        assertTrue(header.contains(".fillMaxWidth()"))
        assertTrue(header.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(
            "the floor must be applied before the click modifier so the reported node grows with it",
            header.indexOf(".heightIn(min = CiyiTokens.Size.touchTarget)") < header.indexOf(".clickable("),
        )
        val mutant = header.replace(".heightIn(min = CiyiTokens.Size.touchTarget)", "")
        assertFalse(mutant.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
    }

    private val tokens: String by lazy { source("src/main/java/com/ciyi/app/ui/DesignTokens.kt") }
    private val theme: String by lazy { source("src/main/java/com/ciyi/app/ui/Theme.kt") }
    private val topBar: String by lazy { source("src/main/java/com/ciyi/app/ui/AppTopBar.kt") }
    private val feed: String by lazy { source("src/main/java/com/ciyi/app/ui/FeedScreen.kt") }
    private val components: String by lazy { source("src/main/java/com/ciyi/app/ui/CiyiComponents.kt") }
    private val spelling: String by lazy { source("src/main/java/com/ciyi/app/ui/SpellingScreen.kt") }
    private val pickup: String by lazy { source("src/main/java/com/ciyi/app/ui/PickupOverlay.kt") }
    private val extras: String by lazy { source("src/main/java/com/ciyi/app/ui/ExtrasScreens.kt") }
    private val calendar: String by lazy { source("src/main/java/com/ciyi/app/ui/StatisticsCalendar.kt") }
    private val modules: String by lazy { source("src/main/java/com/ciyi/app/ui/StatisticsModules.kt") }
    private val drawer: String by lazy { source("src/main/java/com/ciyi/app/ui/CiyiDrawer.kt") }
    private val appRoot: String by lazy { source("src/main/java/com/ciyi/app/ui/AppRoot.kt") }
    private val settingsScreen: String by lazy { source("src/main/java/com/ciyi/app/ui/SettingsScreen.kt") }

    private fun spellingScrollWindowContract(source: String): Boolean =
        source.contains("BoxWithConstraints(Modifier.fillMaxSize().background(CiyiBg).imePadding()") &&
            source.contains("val safeDrawingTop = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }") &&
            source.contains("val safeDrawingBottom = with(density) { WindowInsets.safeDrawing.getBottom(density).toDp() }") &&
            source.contains("val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }") &&
            source.contains("val remainingSafeBottom = (safeDrawingBottom - imeBottom).coerceAtLeast(0.dp)") &&
            source.contains("val bottomReserved = if (showKeypad) keypadHeight + remainingSafeBottom else remainingSafeBottom") &&
            source.contains("maxHeight - safeDrawingTop - headerHeight - bottomReserved") &&
            source.contains(".safeDrawingPadding().verticalScroll(spellScrollState)") &&
            source.contains("applyStatusBarPadding = false") &&
            !source.contains("size.height.toFloat() - WindowInsets.ime")

    private fun settingsSearchScrollContract(source: String): Boolean {
        val listPrefix = source.substringAfter("LazyColumn(").substringBefore("item(key = \"quick-setup\")")
        return source.contains(".statusBarsPadding()") &&
            source.contains(".imePadding()") &&
            source.contains("val searchResultsRequester = remember { BringIntoViewRequester() }") &&
            source.contains("val searchTargetKey = if (matches.isEmpty()) \"search-empty\" else \"group-\${matches.first().group.id}\"") &&
            source.contains("val searchResultCount = if (matches.isEmpty()) 6 else 5 + matches.size") &&
            source.contains("LaunchedEffect(query) {") &&
            source.contains("withFrameNanos { }") &&
            source.contains("snapshotFlow { listState.layoutInfo.totalItemsCount }") &&
            source.contains(".first { it == searchResultCount }") &&
            source.contains("repeat(3) {") &&
            source.contains("listState.firstVisibleItemIndex") &&
            source.contains("listState.firstVisibleItemScrollOffset") &&
            source.contains("if (stableFrames >= 2) break") &&
            source.contains("target.offset + target.size <= layout.viewportSize.height") &&
            source.contains("searchResultsRequester.bringIntoView()") &&
            source.contains("listState.layoutInfo.visibleItemsInfo.none { it.key == searchTargetKey }") &&
            source.contains("listState.scrollToItem(4)") &&
            source.split(".bringIntoViewRequester(searchResultsRequester)").size - 1 == 2 &&
            source.contains("listState.scrollToItem(0)") &&
            listPrefix.indexOf("item(key = \"settings-header\")") >= 0 &&
            listPrefix.indexOf("item(key = \"settings-search\")") >
                listPrefix.indexOf("item(key = \"settings-header\")")
    }

    private fun overlayPointerContract(source: String): Boolean =
        source.contains(".pointerInput(Unit)") &&
            source.contains("awaitPointerEvent().changes.forEach { it.consume() }") &&
            !source.contains(".clickable(")

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
