package com.ciyi.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ciyi.app.data.AccentMode
import com.ciyi.app.data.ThemeMode

/**
 * 词忆的克制配色：浅色是暖白纸感 + 低饱和鼠尾草绿，
 * 深色是同色相的暖黑，避免纯黑与高对比刺眼。
 * 所有界面代码只引用在这些 getter 上，主题切换不需要改调用点。
 */
data class CiyiPalette(
    val bg: Color,
    val surface: Color,
    val ink: Color,
    val inkSoft: Color,
    val muted: Color,
    val hairline: Color,
    val accent: Color,
    val accentSoft: Color,
    val warn: Color,
    val hard: Color,
    val switchThumb: Color,
    val switchTrack: Color,
    val switchBorder: Color,
    val disabled: Color,
    val dark: Boolean
)

val CiyiLightPalette = CiyiPalette(
    bg = Color(0xFFFAF8F3),
    surface = Color(0xFFF3F0E8),
    ink = Color(0xFF1D1D1B),
    inkSoft = Color(0xFF4C4A44),
    muted = Color(0xFF6B665C),
    hairline = Color(0xFFE6E1D6),
    accent = Color(0xFF4F6B57),
    accentSoft = Color(0xFFEDF1EC),
    warn = Color(0xFF8F4E47),
    hard = Color(0xFF7A5E2A),
    switchThumb = Color(0xFFFDFCF9),
    switchTrack = Color(0xFFE9E4D9),
    switchBorder = Color(0xFFDDD7CB),
    disabled = Color(0xFF6B665C),
    dark = false
)

val CiyiDarkPalette = CiyiPalette(
    bg = Color(0xFF161513),
    surface = Color(0xFF211F1B),
    ink = Color(0xFFECE9E0),
    inkSoft = Color(0xFFC3BEB2),
    muted = Color(0xFFA29B8C),
    hairline = Color(0xFF322F29),
    accent = Color(0xFF93B19A),
    accentSoft = Color(0xFF24301F),
    warn = Color(0xFFD08B83),
    hard = Color(0xFFCBA85C),
    switchThumb = Color(0xFFD9D5CA),
    switchTrack = Color(0xFF2C2A24),
    switchBorder = Color(0xFF3C3931),
    disabled = Color(0xFFA29B8C),
    dark = true
)

val LocalCiyiPalette = staticCompositionLocalOf { CiyiLightPalette }

/** 四套低饱和强调色（浅/深），背景与文字色共用纸感底色。 */
fun AccentMode.accentColor(dark: Boolean): Color = when (this) {
    AccentMode.SAGE -> if (dark) Color(0xFF93B19A) else Color(0xFF4F6B57)
    AccentMode.MIST -> if (dark) Color(0xFF8FB0C4) else Color(0xFF42657C)
    AccentMode.CLAY -> if (dark) Color(0xFFC09A85) else Color(0xFF7A5442)
    AccentMode.PLUM -> if (dark) Color(0xFFAF92B4) else Color(0xFF6C5071)
}

fun AccentMode.accentSoftColor(dark: Boolean): Color = when (this) {
    AccentMode.SAGE -> if (dark) Color(0xFF24301F) else Color(0xFFEDF1EC)
    AccentMode.MIST -> if (dark) Color(0xFF1F2A33) else Color(0xFFEAF0F4)
    AccentMode.CLAY -> if (dark) Color(0xFF32261F) else Color(0xFFF3ECE7)
    AccentMode.PLUM -> if (dark) Color(0xFF2C2430) else Color(0xFFF0EBF1)
}

val CiyiBg: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.bg
val CiyiSurface: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.surface
val CiyiInk: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.ink
val CiyiInkSoft: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.inkSoft
val CiyiMuted: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.muted
val CiyiHairline: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.hairline
val CiyiAccent: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.accent
val CiyiAccentSoft: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.accentSoft
val CiyiWarn: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.warn
val CiyiHard: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.hard
val CiyiDisabled: Color @Composable @ReadOnlyComposable get() = LocalCiyiPalette.current.disabled

@Composable
fun CiyiPalette.toMaterialScheme() = if (dark) darkColorScheme(
    primary = accent,
    onPrimary = Color(0xFF10160F),
    primaryContainer = accentSoft,
    onPrimaryContainer = accent,
    secondary = inkSoft,
    onSecondary = Color(0xFF10160F),
    background = bg,
    onBackground = ink,
    surface = bg,
    onSurface = ink,
    surfaceVariant = surface,
    onSurfaceVariant = muted,
    outline = hairline,
    outlineVariant = hairline,
    error = warn
) else lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accentSoft,
    onPrimaryContainer = accent,
    secondary = inkSoft,
    onSecondary = Color.White,
    background = bg,
    onBackground = ink,
    surface = bg,
    onSurface = ink,
    surfaceVariant = surface,
    onSurfaceVariant = muted,
    outline = hairline,
    outlineVariant = hairline,
    error = warn
)

private val CiyiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 52.sp,
        lineHeight = 60.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.6.sp
    )
)

/** 三种主题设置统一在这里解析；系统模式下跟随系统深色开关。 */
@Composable
fun ThemeMode.resolveDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun CiyiTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentMode = AccentMode.SAGE,
    content: @Composable () -> Unit
) {
    val dark = mode.resolveDark()
    val base = if (dark) CiyiDarkPalette else CiyiLightPalette
    val palette = base.copy(
        accent = accent.accentColor(dark),
        accentSoft = accent.accentSoftColor(dark)
    )
    CompositionLocalProvider(LocalCiyiPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialScheme(),
            typography = CiyiTypography,
            content = content
        )
    }
}
