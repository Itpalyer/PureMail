package com.puremail.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

/**
 * PureMail 全局主题入口：支持随系统、白天、黑夜、护眼四种主题实时无缝切换。
 */
@Composable
fun PureMailTheme(
    themeMode: PureMailThemeMode = PureMailThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val palette = when (themeMode) {
        PureMailThemeMode.SYSTEM -> if (systemDark) DarkPureMailPalette else LightPureMailPalette
        PureMailThemeMode.LIGHT -> LightPureMailPalette
        PureMailThemeMode.DARK -> DarkPureMailPalette
        PureMailThemeMode.EYE_CARE -> EyeCarePureMailPalette
    }

    // 同步更新响应式色彩 Token，确保首帧及切换时全站即时生效
    if (PureMailColors.activePalette != palette) {
        PureMailColors.activePalette = palette
    }
    SideEffect {
        if (PureMailColors.activePalette != palette) {
            PureMailColors.activePalette = palette
        }
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primaryBlue,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryBlueSoft,
            onPrimaryContainer = palette.textPrimary,
            background = palette.canvasBg,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.chipUnselectedBg,
            onSurfaceVariant = palette.textSecondary,
            outlineVariant = palette.dividerHairline,
        )
    } else {
        lightColorScheme(
            primary = palette.primaryBlue,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryBlueSoft,
            onPrimaryContainer = palette.primaryBlue,
            background = palette.canvasBg,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.chipUnselectedBg,
            onSurfaceVariant = palette.textSecondary,
            outlineVariant = palette.dividerHairline,
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PureMailTypography,
        shapes = PureMailMaterialShapes,
        content = content,
    )
}
