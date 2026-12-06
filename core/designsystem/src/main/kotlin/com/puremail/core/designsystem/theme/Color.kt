package com.puremail.core.designsystem.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * PureMail 全局外观主题模式：随系统 / 白天 / 黑夜 / 护眼。
 */
enum class PureMailThemeMode(val displayName: String, val displayNameEn: String) {
    SYSTEM("随系统", "Follow System"),
    LIGHT("白天", "Light"),
    DARK("黑夜", "Dark"),
    EYE_CARE("护眼", "Eye Care"),
    ;

    fun displayName(isEnglish: Boolean): String = if (isEnglish) displayNameEn else displayName

    fun displayName(lang: ResolvedLanguage): String = when (this) {
        SYSTEM -> trSync(lang, "随系统", "Follow System", "システムに従う", "시스템 설정")
        LIGHT -> trSync(lang, "白天", "Light", "ライト", "라이트")
        DARK -> trSync(lang, "黑夜", "Dark", "ダーク", "다크")
        EYE_CARE -> trSync(lang, "护眼", "Eye Care", "アイケア", "눈 보호")
    }
}

data class PureMailColorPalette(
    val canvasBg: Color,
    val cardSurface: Color,
    val cardSelected: Color,
    val drawerRailBg: Color,
    val primaryBlue: Color,
    val primaryBlueSoft: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val dividerHairline: Color,
    val chipUnselectedBg: Color,
    val badgeGrayBg: Color,
    val shadowAmbient: Color,
    val isDark: Boolean,
)

val LightPureMailPalette = PureMailColorPalette(
    canvasBg = Color(0xFFF5F6F8),
    cardSurface = Color(0xFFFFFFFF),
    cardSelected = Color(0xFFE8EAEF),
    drawerRailBg = Color(0xFFF0F2F5),
    primaryBlue = Color(0xFF1677FF),
    primaryBlueSoft = Color(0xFFE8F2FF),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF1A1C1E),
    textSecondary = Color(0xFF5F6368),
    textTertiary = Color(0xFF8E9299),
    dividerHairline = Color(0xFFECEEF2),
    chipUnselectedBg = Color(0xFFEFF1F5),
    badgeGrayBg = Color(0xFF7A7F87),
    shadowAmbient = Color(0x14000000),
    isDark = false,
)

val DarkPureMailPalette = PureMailColorPalette(
    canvasBg = Color(0xFF0F1115),
    cardSurface = Color(0xFF1A1D24),
    cardSelected = Color(0xFF262B36),
    drawerRailBg = Color(0xFF14171D),
    primaryBlue = Color(0xFF4C9AFF),
    primaryBlueSoft = Color(0xFF1B2B44),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFECEFF4),
    textSecondary = Color(0xFFB0B7C3),
    textTertiary = Color(0xFF7D8594),
    dividerHairline = Color(0xFF282D38),
    chipUnselectedBg = Color(0xFF232732),
    badgeGrayBg = Color(0xFF5E6675),
    shadowAmbient = Color(0x40000000),
    isDark = true,
)

val EyeCarePureMailPalette = PureMailColorPalette(
    canvasBg = Color(0xFFF1ECDC),
    cardSurface = Color(0xFFFAF6E8),
    cardSelected = Color(0xFFE6DFC8),
    drawerRailBg = Color(0xFFEAE4D0),
    primaryBlue = Color(0xFF2B6CB0),
    primaryBlueSoft = Color(0xFFE0ECF4),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF2B2821),
    textSecondary = Color(0xFF5C5649),
    textTertiary = Color(0xFF8A8373),
    dividerHairline = Color(0xFFE3DCBE),
    chipUnselectedBg = Color(0xFFEAE4D2),
    badgeGrayBg = Color(0xFF7C7667),
    shadowAmbient = Color(0x142B2821),
    isDark = false,
)

/**
 * PureMail 响应式色彩设计 Token：切换主题（随系统 / 白天 / 黑夜 / 护眼）时全站所有页面自动实时重绘。
 */
object PureMailColors {
    var activePalette by mutableStateOf(LightPureMailPalette)

    val CanvasBg: Color get() = activePalette.canvasBg
    val CardSurface: Color get() = activePalette.cardSurface
    val CardSelected: Color get() = activePalette.cardSelected
    val DrawerRailBg: Color get() = activePalette.drawerRailBg

    val PrimaryBlue: Color get() = activePalette.primaryBlue
    val PrimaryBlueSoft: Color get() = activePalette.primaryBlueSoft
    val OnPrimary: Color get() = activePalette.onPrimary

    val TextPrimary: Color get() = activePalette.textPrimary
    val TextSecondary: Color get() = activePalette.textSecondary
    val TextTertiary: Color get() = activePalette.textTertiary

    val DividerHairline: Color get() = activePalette.dividerHairline
    val ChipUnselectedBg: Color get() = activePalette.chipUnselectedBg
    val BadgeGrayBg: Color get() = activePalette.badgeGrayBg
    val ShadowAmbient: Color get() = activePalette.shadowAmbient
    val IsDark: Boolean get() = activePalette.isDark

    // 深色静态常量兼容保留
    val DarkCanvasBg = DarkPureMailPalette.canvasBg
    val DarkCardSurface = DarkPureMailPalette.cardSurface
    val DarkCardSelected = DarkPureMailPalette.cardSelected
    val DarkTextPrimary = DarkPureMailPalette.textPrimary
    val DarkTextSecondary = DarkPureMailPalette.textSecondary
    val DarkDividerHairline = DarkPureMailPalette.dividerHairline

    /** 柔光单字头像调色板：(背景色, 文字色) */
    val AvatarPalette: List<Pair<Color, Color>> = listOf(
        Color(0xFFDFF7EA) to Color(0xFF1E8E5A), // 薄荷绿
        Color(0xFFF1E7FE) to Color(0xFF7C3AED), // 浅紫
        Color(0xFFE3F1FE) to Color(0xFF1677FF), // 天蓝
        Color(0xFFFDE8EF) to Color(0xFFD9386A), // 浅粉
        Color(0xFFFFEFE0) to Color(0xFFD96B16), // 浅橙
        Color(0xFFE2F5F7) to Color(0xFF0E808C), // 青绿
    )
}
